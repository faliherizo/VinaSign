package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.bc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.Extensions;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.ocsp.BasicOCSPResp;
import org.bouncycastle.cert.ocsp.CertificateID;
import org.bouncycastle.cert.ocsp.CertificateStatus;
import org.bouncycastle.cert.ocsp.OCSPReqBuilder;
import org.bouncycastle.cert.ocsp.OCSPResp;
import org.bouncycastle.cert.ocsp.OCSPRespBuilder;
import org.bouncycastle.cert.ocsp.RevokedStatus;
import org.bouncycastle.cert.ocsp.SingleResp;
import org.bouncycastle.cert.ocsp.UnknownStatus;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.DelegueOcspDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.ModuleEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port.ProtocoleOcsp.DemandeIllisible;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port.ProtocoleOcsp.ReponseImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Fenetre;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Interrogation;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.RefusOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

class ProtocoleRfc6960Test {

    private static CertificatsDEssai certificats;
    private static JetonSoftHsm ac;
    private static X509Certificate certificatAc;
    private static JetonSoftHsm delegue;
    private static X509Certificate certificatDelegue;
    private static ProtocoleRfc6960 ocsp;

    @BeforeAll
    static void repondeur() throws Exception {
        certificats = new CertificatsDEssai();
        ac = new JetonSoftHsm("EC", false);
        certificatAc = certificats.acSubordonnee(ac.paire.getPublic(), "AC Signatures OCSP ESSAI");
        delegue = new JetonSoftHsm("EC", false);
        certificatDelegue = DelegueOcspDEssai.emettre(ac, certificatAc, delegue.paire.getPublic());
        ocsp = new ProtocoleRfc6960(Map.of("signatures",
                new Repondeur(certificatAc, certificatDelegue, new ClePkcs11(delegue.module, delegue.paire.getPrivate()))));
    }

    private static CertificateID id(X509Certificate emettrice, long numero) throws Exception {
        return new CertificateID(new JcaDigestCalculatorProviderBuilder().build().get(CertificateID.HASH_SHA1),
                new X509CertificateHolder(emettrice.getEncoded()), BigInteger.valueOf(numero));
    }

    private static byte[] demande(byte[] nonce, CertificateID... ids) throws Exception {
        OCSPReqBuilder constructeur = new OCSPReqBuilder();
        for (CertificateID id : ids) {
            constructeur.addRequest(id);
        }
        if (nonce != null) {
            // extnValue : codage DER d'un OCTET STRING contenant le nonce (RFC 8954), comme openssl l'envoie.
            constructeur.setRequestExtensions(new Extensions(new Extension(OCSPObjectIdentifiers.id_pkix_ocsp_nonce, false,
                    new DEROctetString(new DEROctetString(nonce).getEncoded()))));
        }
        return constructeur.build().getEncoded();
    }

    private static Fenetre fenetre() {
        Instant debut = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return new Fenetre(debut, debut.plusSeconds(3600));
    }

    @Test
    void les_questions_sur_une_ac_servie_sont_attribuees_a_cette_ac() throws Exception {
        assertThat(ocsp.lire(demande(null, id(certificatAc, 5), id(certificatAc, 6)))).containsExactly(
                new Interrogation(Optional.of("signatures"), BigInteger.valueOf(5)),
                new Interrogation(Optional.of("signatures"), BigInteger.valueOf(6)));
    }

    @Test
    void une_ac_etrangere_n_est_attribuee_a_aucune_ac() throws Exception {
        assertThat(ocsp.lire(demande(null, id(certificats.ac.certificat(), 5))))
                .containsExactly(new Interrogation(Optional.empty(), BigInteger.valueOf(5)));
    }

    @Test
    void une_demande_illisible_ou_un_nonce_hors_bornes_est_refuse_a_la_lecture() throws Exception {
        assertThatThrownBy(() -> ocsp.lire(new byte[] { 1, 2, 3 })).isInstanceOf(DemandeIllisible.class);
        assertThatThrownBy(() -> ocsp.lire(new byte[0])).isInstanceOf(DemandeIllisible.class);
        assertThatThrownBy(() -> ocsp.lire(demande(new byte[33], id(certificatAc, 1)))).isInstanceOf(DemandeIllisible.class);
        assertThatThrownBy(() -> ocsp.lire(demande(new byte[0], id(certificatAc, 1)))).isInstanceOf(DemandeIllisible.class);
        assertThat(ocsp.lire(demande(new byte[32], id(certificatAc, 1)))).hasSize(1);
        assertThat(ocsp.lire(demande(new byte[1], id(certificatAc, 1)))).hasSize(1);
    }

    @Test
    void la_reponse_est_signee_par_le_delegue_designe_par_sa_cle_et_reprend_le_nonce() throws Exception {
        byte[] nonce = { 7, 7, 7, 7, 7, 7, 7, 7 };
        Fenetre fenetre = fenetre();
        Instant revocation = fenetre.debut().minusSeconds(3600);
        OCSPResp reponse = new OCSPResp(ocsp.repondre(demande(nonce, id(certificatAc, 1), id(certificatAc, 2), id(certificatAc, 3)),
                "signatures", List.of(new Statut.Bon(), new Statut.Revoque(revocation, 1), new Statut.Inconnu()), fenetre));
        assertThat(reponse.getStatus()).isEqualTo(OCSPRespBuilder.SUCCESSFUL);
        BasicOCSPResp base = (BasicOCSPResp) reponse.getResponseObject();
        assertThat(base.isSignatureValid(new JcaContentVerifierProviderBuilder().build(certificatDelegue.getPublicKey()))).isTrue();
        assertThat(base.getResponderId().toASN1Primitive().getKeyHash()).isNotNull();
        assertThat(base.getCerts()).extracting(X509CertificateHolder::getSerialNumber).containsExactly(certificatDelegue.getSerialNumber());
        assertThat(DEROctetString.getInstance(base.getExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nonce).getParsedValue()).getOctets())
                .isEqualTo(nonce);
        assertThat(base.getProducedAt().toInstant()).isEqualTo(fenetre.debut());
        SingleResp[] statuts = base.getResponses();
        assertThat(statuts[0].getCertStatus()).isEqualTo(CertificateStatus.GOOD);
        assertThat(statuts[0].getCertID().getSerialNumber()).isEqualTo(BigInteger.ONE);
        assertThat(statuts[0].getThisUpdate().toInstant()).isEqualTo(fenetre.debut());
        assertThat(statuts[0].getNextUpdate().toInstant()).isEqualTo(fenetre.fin());
        RevokedStatus revoque = (RevokedStatus) statuts[1].getCertStatus();
        assertThat(revoque.getRevocationTime().toInstant()).isEqualTo(revocation);
        assertThat(revoque.getRevocationReason()).isEqualTo(1);
        assertThat(statuts[2].getCertStatus()).isInstanceOf(UnknownStatus.class);
    }

    @Test
    void sans_nonce_demande_la_reponse_n_en_porte_pas() throws Exception {
        BasicOCSPResp base = (BasicOCSPResp) new OCSPResp(ocsp.repondre(demande(null, id(certificatAc, 1)), "signatures",
                List.of(new Statut.Bon()), fenetre())).getResponseObject();
        assertThat(base.getExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nonce)).isNull();
    }

    @Test
    void les_refus_sont_des_reponses_du_protocole_sans_signature() throws Exception {
        assertThat(new OCSPResp(ocsp.refuser(RefusOcsp.DEMANDE_MALFORMEE)).getStatus()).isEqualTo(OCSPRespBuilder.MALFORMED_REQUEST);
        assertThat(new OCSPResp(ocsp.refuser(RefusOcsp.NON_AUTORISEE)).getStatus()).isEqualTo(OCSPRespBuilder.UNAUTHORIZED);
        assertThat(new OCSPResp(ocsp.refuser(RefusOcsp.ERREUR_INTERNE)).getStatus()).isEqualTo(OCSPRespBuilder.INTERNAL_ERROR);
        byte[] copie = ocsp.refuser(RefusOcsp.NON_AUTORISEE);
        copie[0] = 0;
        assertThat(ocsp.refuser(RefusOcsp.NON_AUTORISEE)[0]).as("le refus codé au démarrage n'est pas altérable").isNotZero();
    }

    @Test
    void un_module_perdu_apres_le_demarrage_rend_la_reponse_impossible() throws Exception {
        ModuleEssai module = new ModuleEssai();
        KeyPair paire = KeyPairGenerator.getInstance("EC").generateKeyPair();
        var repondeur = new ProtocoleRfc6960(Map.of("essai", new Repondeur(certificats.ac.certificat(),
                certificats.delegueOcsp(paire.getPublic(), true), new ClePkcs11(module, paire.getPrivate()))));
        byte[] demande = demande(null, id(certificats.ac.certificat(), 1));
        module.tomberEnPanne();
        assertThatThrownBy(() -> repondeur.repondre(demande, "essai", List.of(new Statut.Bon()), fenetre()))
                .isInstanceOf(ReponseImpossible.class);
    }

    @Test
    void un_delegue_non_emis_par_l_ac_sans_usage_ocsp_ou_d_une_autre_cle_est_refuse_au_demarrage() throws Exception {
        var cleDelegue = new ClePkcs11(delegue.module, delegue.paire.getPrivate());
        assertThatThrownBy(() -> new ProtocoleRfc6960(Map.of("x", new Repondeur(certificats.ac.certificat(), certificatDelegue,
                cleDelegue)))).isInstanceOf(IllegalStateException.class).hasMessageContaining("inutilisable");
        KeyPair paire = KeyPairGenerator.getInstance("EC").generateKeyPair();
        var cleLogicielle = new ClePkcs11(new ModuleEssai(), paire.getPrivate());
        assertThatThrownBy(() -> new ProtocoleRfc6960(Map.of("x", new Repondeur(certificats.ac.certificat(),
                certificats.delegueOcsp(paire.getPublic(), false), cleLogicielle)))).hasMessageContaining("OCSPSigning");
        assertThatThrownBy(() -> new ProtocoleRfc6960(Map.of("x", new Repondeur(certificats.ac.certificat(),
                certificats.tsa(paire.getPublic(), true), cleLogicielle)))).hasMessageContaining("OCSPSigning");
        var autreCle = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
        assertThatThrownBy(() -> new ProtocoleRfc6960(Map.of("x", new Repondeur(certificats.ac.certificat(),
                certificats.delegueOcsp(autreCle, true), cleLogicielle)))).hasMessageContaining("ne correspond pas");
    }

    @Test
    void sans_delegue_declare_le_repondeur_n_attribue_rien_et_refuse_selon_le_protocole() throws Exception {
        var sansDelegue = new ProtocoleRfc6960(Map.of());
        assertThat(sansDelegue.lire(demande(null, id(certificatAc, 1))))
                .containsExactly(new Interrogation(Optional.empty(), BigInteger.ONE));
        assertThat(new OCSPResp(sansDelegue.refuser(RefusOcsp.NON_AUTORISEE)).getStatus()).isEqualTo(OCSPRespBuilder.UNAUTHORIZED);
    }
}
