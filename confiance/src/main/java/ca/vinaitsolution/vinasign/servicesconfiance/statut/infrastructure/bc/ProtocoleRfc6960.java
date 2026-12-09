package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.bc;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.Extensions;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.ocsp.BasicOCSPRespBuilder;
import org.bouncycastle.cert.ocsp.CertificateID;
import org.bouncycastle.cert.ocsp.CertificateStatus;
import org.bouncycastle.cert.ocsp.OCSPException;
import org.bouncycastle.cert.ocsp.OCSPReq;
import org.bouncycastle.cert.ocsp.OCSPRespBuilder;
import org.bouncycastle.cert.ocsp.Req;
import org.bouncycastle.cert.ocsp.RespID;
import org.bouncycastle.cert.ocsp.RevokedStatus;
import org.bouncycastle.cert.ocsp.UnknownStatus;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.Concordance;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.SignataireDuModule;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port.ProtocoleOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Fenetre;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Interrogation;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.RefusOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

/**
 * OCSP (RFC 6960) avec Bouncy Castle. Chaque AC servie a son délégué : certificat émis par l'AC, usage {@code OCSPSigning},
 * clé non extractible dans le module ; il est vérifié au démarrage (émis par l'AC, usage, concordance avec la clé). Le
 * répondeur est désigné par l'empreinte de sa clé (responderID byKey) et joint son certificat. Le nonce de la demande
 * (RFC 8954 : 1 à 32 octets) est repris dans la réponse ; un nonce hors de ces bornes rend la demande malformée.
 */
public class ProtocoleRfc6960 implements ProtocoleOcsp {

    private static final int NONCE_MAXIMAL = 32;

    private final Map<String, Repondeur> repondeurs;
    private final Map<String, X509CertificateHolder> autorites;
    private final DigestCalculatorProvider condenseurs;
    private final Map<RefusOcsp, byte[]> refus;

    public ProtocoleRfc6960(Map<String, Repondeur> repondeurs) {
        this.repondeurs = Map.copyOf(repondeurs);
        try {
            this.condenseurs = new JcaDigestCalculatorProviderBuilder().build();
            Map<String, X509CertificateHolder> porteurs = new java.util.HashMap<>();
            for (Map.Entry<String, Repondeur> e : this.repondeurs.entrySet()) {
                exigerDelegue(e.getKey(), e.getValue());
                porteurs.put(e.getKey(), new X509CertificateHolder(e.getValue().autorite().getEncoded()));
            }
            this.autorites = Map.copyOf(porteurs);
            this.refus = encoderLesRefus();
        } catch (GeneralSecurityException | IOException | OperatorCreationException | OCSPException e) {
            throw new IllegalStateException("Répondeur OCSP inutilisable : délégué invalide ou codage impossible.", e);
        }
    }

    static void exigerDelegue(String code, Repondeur repondeur) throws GeneralSecurityException, IOException {
        X509Certificate delegue = repondeur.delegue();
        delegue.verify(repondeur.autorite().getPublicKey());
        if (delegue.getExtendedKeyUsage() == null || !delegue.getExtendedKeyUsage().contains(KeyPurposeId.id_kp_OCSPSigning.getId())) {
            throw new IllegalStateException("Le délégué OCSP de l'AC « " + code + " » doit porter l'usage OCSPSigning.");
        }
        Concordance.exiger(repondeur.cle(), delegue);
    }

    private static Map<RefusOcsp, byte[]> encoderLesRefus() throws OCSPException, IOException {
        Map<RefusOcsp, byte[]> codes = new EnumMap<>(RefusOcsp.class);
        codes.put(RefusOcsp.DEMANDE_MALFORMEE, new OCSPRespBuilder().build(OCSPRespBuilder.MALFORMED_REQUEST, null).getEncoded());
        codes.put(RefusOcsp.NON_AUTORISEE, new OCSPRespBuilder().build(OCSPRespBuilder.UNAUTHORIZED, null).getEncoded());
        codes.put(RefusOcsp.ERREUR_INTERNE, new OCSPRespBuilder().build(OCSPRespBuilder.INTERNAL_ERROR, null).getEncoded());
        return codes;
    }

    @Override
    public List<Interrogation> lire(byte[] demande) {
        try {
            OCSPReq requete = new OCSPReq(demande);
            exigerNonceBorne(requete);
            List<Interrogation> interrogations = new ArrayList<>();
            for (Req question : requete.getRequestList()) {
                CertificateID id = question.getCertID();
                interrogations.add(new Interrogation(autoriteDe(id), id.getSerialNumber()));
            }
            return interrogations;
        } catch (IOException | OCSPException | RuntimeException e) {
            throw new DemandeIllisible(e);
        }
    }

    private static void exigerNonceBorne(OCSPReq requete) {
        Extension nonce = requete.getExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nonce);
        if (nonce != null) {
            int longueur = ASN1OctetString.getInstance(nonce.getParsedValue()).getOctets().length;
            if (longueur < 1 || longueur > NONCE_MAXIMAL) {
                throw new IllegalArgumentException("Nonce OCSP hors de 1 à 32 octets.");
            }
        }
    }

    private Optional<String> autoriteDe(CertificateID id) throws OCSPException {
        for (Map.Entry<String, X509CertificateHolder> e : autorites.entrySet()) {
            if (id.matchesIssuer(e.getValue(), condenseurs)) {
                return Optional.of(e.getKey());
            }
        }
        return Optional.empty();
    }

    @Override
    public byte[] repondre(byte[] demande, String autorite, List<Statut> statuts, Fenetre fenetre) {
        Repondeur repondeur = repondeurs.get(autorite);
        try {
            OCSPReq requete = new OCSPReq(demande);
            X509CertificateHolder delegue = new X509CertificateHolder(repondeur.delegue().getEncoded());
            BasicOCSPRespBuilder reponse = new BasicOCSPRespBuilder(new RespID(SubjectPublicKeyInfo.getInstance(
                    repondeur.delegue().getPublicKey().getEncoded()), condenseurs.get(CertificateID.HASH_SHA1)));
            Req[] questions = requete.getRequestList();
            for (int i = 0; i < questions.length; i++) {
                reponse.addResponse(questions[i].getCertID(), statut(statuts.get(i)), Date.from(fenetre.debut()),
                        Date.from(fenetre.fin()), null);
            }
            Extension nonce = requete.getExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nonce);
            if (nonce != null) {
                reponse.setResponseExtensions(new Extensions(nonce));
            }
            var signee = reponse.build(new SignataireDuModule(repondeur.cle()), new X509CertificateHolder[] { delegue },
                    Date.from(fenetre.debut()));
            return new OCSPRespBuilder().build(OCSPRespBuilder.SUCCESSFUL, signee).getEncoded();
        } catch (IOException | GeneralSecurityException | OCSPException | OperatorCreationException
                 | IllegalStateException e) {
            throw new ReponseImpossible(e);
        }
    }

    private static CertificateStatus statut(Statut statut) {
        return switch (statut) {
            case Statut.Bon bon -> CertificateStatus.GOOD;
            case Statut.Inconnu inconnu -> new UnknownStatus();
            case Statut.Revoque revoque -> new RevokedStatus(Date.from(revoque.le()), revoque.raison());
        };
    }

    @Override
    public byte[] refuser(RefusOcsp motif) {
        return refus.get(motif).clone();
    }
}
