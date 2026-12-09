package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.CeremonieDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.Pkilint;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ModeCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * VS-154 : cérémonie de la racine conduite par l'outil, de bout en bout, sur SoftHSM2 — répétition à blanc, puis
 * production sur la foi de la répétition, puis CRL semestrielle d'une racine existante.
 */
class CeremonieTest {

    static CeremonieDEssai essai;

    @BeforeAll
    static void preparer() throws Exception {
        essai = new CeremonieDEssai();
    }

    static X509Certificate certificat(Path fichier) {
        return ChainePem.lire(fichier).get(0);
    }

    @Test
    void la_repetition_puis_la_production_creent_racine_ac_et_crl_sous_un_proces_verbal_signe() throws Exception {
        Path repetition = essai.dossier.resolve("repetition");
        StringWriter annonces = new StringWriter();
        ProcesVerbal pvRepetition = LancementCeremonie.executer(essai.arguments("racine-rep-" + UUID.randomUUID(), repetition, "repetition"),
                JetonSoftHsm.PIN.toCharArray(), CeremonieDEssai.console(annonces), essai.horloge);
        assertThat(pvRepetition.mode()).isEqualTo(ModeCeremonie.REPETITION);
        assertThat(annonces.toString()).contains("Refusé : « temoin-1 » ne tient pas le rôle « maitre-de-ceremonie ».",
                "Étape racine — Générer la clé de la racine et l'auto-signer", pvRepetition.empreinte());

        Path production = essai.dossier.resolve("production");
        ProcesVerbal pv = LancementCeremonie.executer(essai.arguments("racine-prod-" + UUID.randomUUID(), production, "production",
                "--repetition=" + repetition.resolve(ArchivePvFichiers.TEXTE)), JetonSoftHsm.PIN.toCharArray(),
                CeremonieDEssai.console(new StringWriter()), essai.horloge);
        assertThat(pv.mode()).isEqualTo(ModeCeremonie.PRODUCTION);
        assertThat(pv.empreinteScript()).isEqualTo(pvRepetition.empreinteScript());

        X509Certificate racine = certificat(production.resolve("racine.pem"));
        racine.verify(racine.getPublicKey());
        assertThat(racine.getSigAlgName()).isEqualTo("SHA384withECDSA");
        assertThat(racine.getBasicConstraints()).isEqualTo(1);
        assertThat(Pkilint.erreurs(racine)).isEmpty();
        X509Certificate ac = certificat(production.resolve("ac-signatures.pem"));
        ac.verify(racine.getPublicKey());
        assertThat(ac.getBasicConstraints()).isZero();
        assertThat(ac.getSubjectX500Principal().getName()).contains("CN=AC Signatures Vina ESSAI", "O=Vina IT Solution");
        assertThat(Pkilint.erreurs(ac)).isEmpty();
        X509CRL crl = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(Files.newInputStream(production.resolve("racine.crl")));
        crl.verify(racine.getPublicKey());
        assertThat(crl.getNextUpdate().toInstant()).isEqualTo(essai.maintenant.plus(Duration.ofDays(183)));

        assertThat(pv.etapes()).extracting(e -> e.resultat()).element(1)
                .isEqualTo("sha256:" + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(racine.getEncoded())));
        byte[] texte = Files.readAllBytes(production.resolve(ArchivePvFichiers.TEXTE));
        assertThat(new String(texte, StandardCharsets.UTF_8)).isEqualTo(pv.texte());
        CMSSignedData signature = new CMSSignedData(new CMSProcessableByteArray(texte), Files.readAllBytes(production.resolve(ArchivePvFichiers.SIGNATURE)));
        assertThat(signature.getSignerInfos().getSigners().iterator().next()
                .verify(new JcaSimpleSignerInfoVerifierBuilder().build(racine))).isTrue();
        assertThat(signature.getCertificates().getMatches(null)).singleElement()
                .isEqualTo(new org.bouncycastle.cert.X509CertificateHolder(racine.getEncoded()));
    }

    @Test
    void sans_repetition_la_production_est_refusee() throws Exception {
        assertThatThrownBy(() -> LancementCeremonie.executer(essai.arguments("racine-x", essai.dossier.resolve("refus"), "production"),
                JetonSoftHsm.PIN.toCharArray(), CeremonieDEssai.console(new StringWriter()), essai.horloge))
                .isInstanceOf(CeremonieRefusee.class).hasMessage("La production exige --repetition=<procès-verbal>.");
    }

    @Test
    void la_crl_semestrielle_d_une_racine_existante_se_signe_par_son_etiquette() throws Exception {
        String etiquette = "racine-crl-" + UUID.randomUUID();
        Path creation = essai.dossier.resolve("creation-crl");
        LancementCeremonie.executer(essai.arguments(etiquette, creation, "repetition"), JetonSoftHsm.PIN.toCharArray(),
                CeremonieDEssai.console(new StringWriter()), essai.horloge);
        Path script = essai.ecrire("crl-semestrielle.json", """
                {"code": "crl-semestrielle", "version": "1", "roleTemoin": "temoin", "etapes": [
                  {"code": "crl", "libelle": "Signer la CRL semestrielle", "nature": "CRL_RACINE_SIGNEE", "role": "officier-securite",
                   "parametres": {"numero": "2", "validite": "P183D", "fichier": "racine-2.crl"}}]}""");
        Path sortie = essai.dossier.resolve("semestrielle");
        var a = LancementCeremonie.Arguments.lire("--script=" + script, "--participants=" + essai.participants(), "--profils=" + CeremonieDEssai.PROFILS,
                "--module=" + essai.module, "--etiquette=" + etiquette, "--condensat=SHA-384", "--racine=racine", "--sortie=" + sortie,
                "--mode=REPETITION", "--certificat-racine=" + creation.resolve("racine.pem"));
        ProcesVerbal pv = LancementCeremonie.executer(a, JetonSoftHsm.PIN.toCharArray(), new LancementCeremonie.Console(
                new BufferedReader(new StringReader("officier\ntemoin-1\n")), new PrintWriter(new StringWriter())), essai.horloge);
        X509CRL crl = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(Files.newInputStream(sortie.resolve("racine-2.crl")));
        crl.verify(certificat(creation.resolve("racine.pem")).getPublicKey());
        assertThat(pv.etapes()).hasSize(1);
        assertThat(Files.exists(sortie.resolve(ArchivePvFichiers.SIGNATURE))).isTrue();
    }

    @Test
    void les_arguments_sont_nommes_complets_et_le_mode_connu() {
        String[] complets = {"--script=s", "--participants=p", "--profils=y", "--module=m", "--etiquette=e", "--condensat=SHA-384",
                "--racine=r", "--sortie=o", "--mode=repetition"};
        var a = LancementCeremonie.Arguments.lire(complets);
        assertThat(a.mode()).isEqualTo(ModeCeremonie.REPETITION);
        assertThat(a.repetition()).isEmpty();
        assertThat(a.certificatRacine()).isEmpty();
        assertThat(a.etiquette()).isEqualTo("e");
        assertThatThrownBy(() -> LancementCeremonie.Arguments.lire("--inconnu=1")).hasMessage("Argument inconnu ou mal formé (--nom=valeur attendu).");
        assertThatThrownBy(() -> LancementCeremonie.Arguments.lire("script=s")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> LancementCeremonie.Arguments.lire("--=s")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> LancementCeremonie.Arguments.lire("-script=s")).isInstanceOf(CeremonieRefusee.class);
        assertThat(LancementCeremonie.Arguments.lire(java.util.stream.Stream.concat(java.util.Arrays.stream(complets),
                java.util.stream.Stream.of("--repetition=a=b")).toArray(String[]::new)).repetition()).contains(Path.of("a=b"));
        assertThatThrownBy(() -> LancementCeremonie.Arguments.lire("--script")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> LancementCeremonie.Arguments.lire("--script=s")).hasMessageStartingWith("Arguments obligatoires : [condensat,");
        String[] modeInconnu = complets.clone();
        modeInconnu[8] = "--mode=essai";
        assertThatThrownBy(() -> LancementCeremonie.Arguments.lire(modeInconnu)).hasMessage("Mode : repetition ou production.");
    }

    @Test
    void un_dossier_de_sortie_impossible_arrete_la_ceremonie(@TempDir Path temporaire) throws Exception {
        Path fichier = Files.writeString(temporaire.resolve("occupe"), "x");
        assertThatThrownBy(() -> LancementCeremonie.executer(essai.arguments("racine-y", fichier.resolve("sous"), "repetition"),
                JetonSoftHsm.PIN.toCharArray(), CeremonieDEssai.console(new StringWriter()), essai.horloge))
                .hasMessage("Dossier de sortie impossible à créer.");
    }
}
