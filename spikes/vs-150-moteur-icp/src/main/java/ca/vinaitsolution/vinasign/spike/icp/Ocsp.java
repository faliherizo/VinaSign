package ca.vinaitsolution.vinasign.spike.icp;

import java.util.Date;
import java.util.Map;

import org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.Extensions;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cert.ocsp.BasicOCSPRespBuilder;
import org.bouncycastle.cert.ocsp.CertificateID;
import org.bouncycastle.cert.ocsp.CertificateStatus;
import org.bouncycastle.cert.ocsp.OCSPReq;
import org.bouncycastle.cert.ocsp.OCSPResp;
import org.bouncycastle.cert.ocsp.OCSPRespBuilder;
import org.bouncycastle.cert.ocsp.Req;
import org.bouncycastle.cert.ocsp.RespID;
import org.bouncycastle.cert.ocsp.RevokedStatus;
import org.bouncycastle.cert.ocsp.UnknownStatus;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

/**
 * Répondeur OCSP RFC 6960 signé par un délégué de chaque AC émettrice (id-pkix-ocsp-nocheck). Un numéro que l'AC n'a
 * pas émis est « inconnu », jamais « bon ». Le nonce de la requête est renvoyé.
 */
final class Ocsp {

    private static final Map<String, String> DELEGUES = Map.of(
            "ac-signatures", "ocsp-signatures", "ac-infrastructure", "ocsp-infrastructure");
    private final Hierarchie hierarchie;
    private final DigestCalculatorProvider condenses;

    Ocsp(Hierarchie hierarchie) throws Exception {
        this.hierarchie = hierarchie;
        this.condenses = new JcaDigestCalculatorProviderBuilder().build();
    }

    byte[] repondre(byte[] corps) throws Exception {
        OCSPReq requete = new OCSPReq(corps);
        Req[] demandes = requete.getRequestList();
        if (demandes.length == 0) {
            return new OCSPRespBuilder().build(OCSPRespBuilder.MALFORMED_REQUEST, null).getEncoded();
        }
        String autorite = autoriteDe(demandes[0].getCertID());
        if (autorite == null) {
            return new OCSPRespBuilder().build(OCSPRespBuilder.UNAUTHORIZED, null).getEncoded();
        }
        Hierarchie.Emis delegue = hierarchie.emis.get(DELEGUES.get(autorite));
        X509CertificateHolder certificatDelegue = new JcaX509CertificateHolder(delegue.certificat());
        BasicOCSPRespBuilder reponse = new BasicOCSPRespBuilder(
                new RespID(certificatDelegue.getSubjectPublicKeyInfo(), condenses.get(CertificateID.HASH_SHA1)));
        Date maintenant = new Date();
        for (Req demande : demandes) {
            reponse.addResponse(demande.getCertID(), statut(demande.getCertID(), autorite), maintenant,
                    new Date(maintenant.getTime() + 3_600_000), null);
        }
        Extension nonce = requete.getExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nonce);
        if (nonce != null) {
            reponse.setResponseExtensions(new Extensions(nonce));
        }
        var signataire = new JcaContentSignerBuilder("SHA256withECDSA").setProvider(hierarchie.hsm.fournisseur())
                .build(delegue.cle());
        OCSPResp signee = new OCSPRespBuilder().build(OCSPRespBuilder.SUCCESSFUL,
                reponse.build(signataire, new X509CertificateHolder[] { certificatDelegue }, maintenant));
        return signee.getEncoded();
    }

    private String autoriteDe(CertificateID identifiant) throws Exception {
        for (String autorite : DELEGUES.keySet()) {
            var certificat = new JcaX509CertificateHolder(hierarchie.emis.get(autorite).certificat());
            if (identifiant.matchesIssuer(certificat, condenses)) {
                return autorite;
            }
        }
        return null;
    }

    private CertificateStatus statut(CertificateID identifiant, String autorite) throws Exception {
        if (hierarchie.revoques.contains(identifiant.getSerialNumber())) {
            return new RevokedStatus(new Date(), org.bouncycastle.asn1.x509.CRLReason.keyCompromise);
        }
        for (Hierarchie.Emis e : hierarchie.emis.values()) {
            var emetteur = new JcaX509CertificateHolder(hierarchie.emis.get(autorite).certificat());
            if (e.certificat().getSerialNumber().equals(identifiant.getSerialNumber())
                    && e.certificat().getIssuerX500Principal().equals(hierarchie.emis.get(autorite).certificat().getSubjectX500Principal())
                    && identifiant.matchesIssuer(emetteur, condenses)) {
                return CertificateStatus.GOOD;
            }
        }
        return new UnknownStatus();
    }
}
