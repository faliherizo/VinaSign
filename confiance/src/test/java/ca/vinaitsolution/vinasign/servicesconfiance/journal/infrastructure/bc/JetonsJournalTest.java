package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.bc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal.HorodatageIndisponible;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.MotifJeton;
import java.math.BigInteger;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.cmp.PKIFailureInfo;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampResponseGenerator;
import org.bouncycastle.tsp.TimeStampToken;
import org.bouncycastle.cms.CMSSignedData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** VS-155 : jeton d'ancrage demandé par le protocole RFC 3161, puis vérifié hors ligne contre la hiérarchie configurée. */
class JetonsJournalTest {

    static final Empreinte TETE = Empreinte.calculer("tête du journal");
    static final byte[] OCTETS = HexFormat.of().parseHex(TETE.hex());
    static CertificatsDEssai certificats;
    static TsaLogicielle tsa;
    static VerificationJetonBc verification;

    @BeforeAll
    static void hierarchie() throws Exception {
        certificats = new CertificatsDEssai();
        tsa = new TsaLogicielle(certificats);
        verification = new VerificationJetonBc(List.of(certificats.ac.certificat()));
    }

    private HorodatageParVinaSignTime horodatage(java.util.function.UnaryOperator<byte[]> reponse) throws Exception {
        return new HorodatageParVinaSignTime(reponse, () -> BigInteger.valueOf(1234), tsa.chaine());
    }

    @Test
    void le_jeton_atteste_la_tete_porte_les_certificats_et_se_verifie_hors_ligne() throws Exception {
        AtomicReference<TimeStampRequest> demande = new AtomicReference<>();
        JetonHorodatage jeton = horodatage(d -> {
            try {
                demande.set(new TimeStampRequest(d));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return tsa.apply(d);
        }).horodater(TETE);
        assertThat(demande.get().getMessageImprintAlgOID()).isEqualTo(NISTObjectIdentifiers.id_sha256);
        assertThat(demande.get().getMessageImprintDigest()).isEqualTo(OCTETS);
        assertThat(demande.get().getNonce()).isEqualTo(BigInteger.valueOf(1234));
        assertThat(demande.get().getCertReq()).isTrue();
        TimeStampToken lu = new TimeStampToken(new CMSSignedData(jeton.der()));
        assertThat(lu.getCertificates().getMatches(null)).hasSize(2);
        assertThat(jeton.instant()).isEqualTo(tsa.instant);
        assertThat(verification.verifier(jeton.der(), TETE)).isEqualTo(new ControleJeton.Valide(tsa.instant));
    }

    @Test
    void la_chaine_de_la_tsa_est_rendue_en_der_par_copie() throws Exception {
        HorodatageParVinaSignTime h = horodatage(tsa);
        assertThat(h.certificats()).hasSize(2);
        assertThat(h.certificats().get(0)).isEqualTo(tsa.certificat.getEncoded());
        assertThat(h.certificats().get(1)).isEqualTo(certificats.ac.certificat().getEncoded());
        h.certificats().get(0)[0] = 0;
        assertThat(h.certificats().get(0)).isEqualTo(tsa.certificat.getEncoded());
    }

    @Test
    void un_refus_de_la_tsa_est_une_indisponibilite() throws Exception {
        byte[] refus = new TimeStampResponseGenerator(null, null).generateRejectedResponse(
                new org.bouncycastle.tsp.TSPValidationException("hors tolérance", PKIFailureInfo.timeNotAvailable)).getEncoded();
        assertThat(new org.bouncycastle.tsp.TimeStampResponse(refus).getStatus()).isEqualTo(PKIStatus.REJECTION);
        assertThatThrownBy(() -> horodatage(d -> refus).horodater(TETE)).isInstanceOf(HorodatageIndisponible.class)
                .hasMessageContaining("refusée").hasMessageContaining("statut 2");
    }

    @Test
    void une_reponse_qui_ne_correspond_pas_a_la_demande_ou_illisible_est_une_indisponibilite() throws Exception {
        byte[] autre = tsa.apply(new org.bouncycastle.tsp.TimeStampRequestGenerator().generate(NISTObjectIdentifiers.id_sha256,
                new byte[32], BigInteger.ONE).getEncoded());
        assertThatThrownBy(() -> horodatage(d -> autre).horodater(TETE)).isInstanceOf(HorodatageIndisponible.class)
                .hasMessageContaining("inexploitable");
        assertThatThrownBy(() -> horodatage(d -> new byte[] {1, 2}).horodater(TETE)).isInstanceOf(HorodatageIndisponible.class)
                .hasMessageContaining("inexploitable").hasCauseInstanceOf(org.bouncycastle.tsp.TSPException.class);
    }

    @Test
    void un_jeton_illisible_ou_sur_une_autre_empreinte_est_refuse() throws Exception {
        assertThat(verification.verifier(new byte[] {1, 2, 3}, TETE)).isEqualTo(new ControleJeton.Invalide(MotifJeton.ILLISIBLE));
        assertThat(verification.verifier(tsa.jeton(new byte[32]), TETE))
                .isEqualTo(new ControleJeton.Invalide(MotifJeton.EMPREINTE_DIFFERENTE));
        ASN1ObjectIdentifier sha3 = NISTObjectIdentifiers.id_sha3_256;
        assertThat(verification.verifier(tsa.jeton(OCTETS, sha3, true, tsa.cles.getPrivate()), TETE))
                .as("mêmes octets, autre condensé").isEqualTo(new ControleJeton.Invalide(MotifJeton.EMPREINTE_DIFFERENTE));
    }

    @Test
    void un_jeton_sans_certificat_ou_signe_par_une_autre_cle_est_refuse() throws Exception {
        assertThat(verification.verifier(tsa.jeton(OCTETS, NISTObjectIdentifiers.id_sha256, false, tsa.cles.getPrivate()), TETE))
                .isEqualTo(new ControleJeton.Invalide(MotifJeton.CERTIFICAT_HORS_HIERARCHIE));
        assertThat(verification.verifier(tsa.jeton(OCTETS, NISTObjectIdentifiers.id_sha256, true, TsaLogicielle.paire().getPrivate()), TETE))
                .isEqualTo(new ControleJeton.Invalide(MotifJeton.SIGNATURE_INVALIDE));
    }

    @Test
    void une_tsa_hors_de_la_hierarchie_configuree_est_refusee_meme_avec_un_jeton_bien_signe() throws Exception {
        VerificationJetonBc autreHierarchie = new VerificationJetonBc(List.of(new CertificatsDEssai().ac.certificat()));
        assertThat(autreHierarchie.verifier(tsa.jeton(OCTETS), TETE))
                .isEqualTo(new ControleJeton.Invalide(MotifJeton.CERTIFICAT_HORS_HIERARCHIE));
    }

    @Test
    void une_tsa_emise_par_une_ac_intermediaire_se_verifie_par_la_seule_racine_grace_a_la_chaine_du_jeton() throws Exception {
        java.security.KeyPair intermediaire = TsaLogicielle.paire();
        java.security.cert.X509Certificate acTsa = certificats.acSubordonnee(intermediaire.getPublic(), "AC TSA ESSAI");
        java.security.KeyPair cles = TsaLogicielle.paire();
        var constructeur = new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(acTsa, BigInteger.valueOf(7_000_001),
                java.util.Date.from(Instant.now().minusSeconds(60)), java.util.Date.from(Instant.now().plusSeconds(86_400)),
                new org.bouncycastle.asn1.x500.X500Name("CN=VinaSign Time ESSAI sous AC"), cles.getPublic());
        constructeur.addExtension(org.bouncycastle.asn1.x509.Extension.extendedKeyUsage, true,
                new org.bouncycastle.asn1.x509.ExtendedKeyUsage(org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_timeStamping));
        java.security.cert.X509Certificate certificatTsa = new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(
                constructeur.build(new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withECDSA")
                        .build(intermediaire.getPrivate())));
        TsaLogicielle sousAc = new TsaLogicielle(certificats, cles, List.of(certificatTsa, acTsa, certificats.ac.certificat()));
        assertThat(verification.verifier(sousAc.jeton(OCTETS), TETE)).as("intermédiaire trouvé dans les certificats du jeton")
                .isEqualTo(new ControleJeton.Valide(sousAc.instant));
    }

    @Test
    void le_chemin_se_valide_a_l_instant_du_jeton_et_non_a_celui_de_la_verification() throws Exception {
        Instant maintenant = Instant.now();
        TsaLogicielle ancienne = new TsaLogicielle(certificats, maintenant.minusSeconds(50), maintenant.minusSeconds(5));
        ancienne.instant = maintenant.minusSeconds(20).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        assertThat(verification.verifier(ancienne.jeton(OCTETS), TETE)).as("certificat expiré aujourd'hui, valide au jeton")
                .isEqualTo(new ControleJeton.Valide(ancienne.instant));
    }

    @Test
    void sans_ancre_configuree_la_verification_refuse_de_demarrer() {
        assertThatThrownBy(() -> new VerificationJetonBc(List.of())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ancre");
    }
}
