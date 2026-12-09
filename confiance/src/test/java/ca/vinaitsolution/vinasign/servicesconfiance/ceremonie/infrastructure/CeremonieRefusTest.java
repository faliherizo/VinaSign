package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.EtapeScript;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.NatureEtape;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ModeCeremonie;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.DERBitString;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.pkcs.CertificationRequest;
import org.bouncycastle.asn1.pkcs.CertificationRequestInfo;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** VS-154 : chaque refus de l'outil de cérémonie arrête l'étape avec un motif clair, sans rien produire de faux. */
class CeremonieRefusTest {

    static Path module;
    static Path dossier;
    static ActionsX509Ceremonie actions;

    @BeforeAll
    static void racine() throws Exception {
        module = new JetonSoftHsm("EC", false).configuration;
        dossier = Files.createTempDirectory("ceremonie-refus");
        actions = actions("racine-refus-" + UUID.randomUUID(), dossier, Optional.empty());
        actions.executer(etape(NatureEtape.RACINE_AUTO_SIGNEE, Map.of("profil", "racine", "algorithme", "EC", "parametre", "secp256r1",
                "sujet", "CN=Racine refus ESSAI", "fichier", "racine.pem")));
    }

    static ActionsX509Ceremonie actions(String etiquette, Path sortie, Optional<java.security.cert.X509Certificate> existant) {
        return new ActionsX509Ceremonie(new ActionsX509Ceremonie.Racine("racine",
                ModuleRacine.ouvrir(module, JetonSoftHsm.PIN.toCharArray(), etiquette), "SHA-256"),
                DocumentsCeremonie.profils(ca.vinaitsolution.vinasign.servicesconfiance.CeremonieDEssai.PROFILS),
                new ActionsX509Ceremonie.Sortie(sortie, () -> BigInteger.valueOf(System.nanoTime()), java.time.Clock.systemUTC()), existant);
    }

    static Path ecrire(String nom, String contenu) throws Exception {
        return Files.writeString(dossier.resolve(nom), contenu);
    }

    static EtapeScript etape(NatureEtape nature, Map<String, String> parametres) {
        return new EtapeScript("etape", "Étape d'essai", nature, "officier", parametres);
    }

    @Test
    void une_racine_deja_certifiee_n_est_pas_recreee() {
        assertThatThrownBy(() -> actions.executer(etape(NatureEtape.RACINE_AUTO_SIGNEE, Map.of("profil", "racine"))))
                .hasMessage("Étape etape : la racine est déjà certifiée.");
        assertThat(actions.executer(etape(NatureEtape.MANUELLE, Map.of()))).isEqualTo("constat attesté");
    }

    @Test
    void sans_certificat_de_racine_rien_n_est_signe_ni_le_proces_verbal() {
        var neuve = actions("racine-neuve-" + UUID.randomUUID(), dossier, Optional.empty());
        assertThatThrownBy(() -> neuve.executer(etape(NatureEtape.CRL_RACINE_SIGNEE, Map.of("numero", "1", "validite", "P1D"))))
                .hasMessage("Étape etape : la racine n'a pas encore de certificat.");
        assertThatThrownBy(neuve::signataire).hasMessage("Aucun certificat de racine pour signer le procès-verbal.");
    }

    @Test
    void une_crl_exige_un_numero_et_une_validite_valides() {
        for (Map<String, String> p : List.of(Map.of("numero", "un", "validite", "P1D"), Map.of("numero", "1", "validite", "1 jour"),
                Map.of("numero", "0", "validite", "P1D"))) {
            assertThatThrownBy(() -> actions.executer(etape(NatureEtape.CRL_RACINE_SIGNEE, p)))
                    .hasMessage("Étape etape : numéro ou validité de CRL invalide.");
        }
    }

    /** VS-206 : la racine révoque une AC subordonnée compromise par sa CRL, avec le motif et la date déclarés. */
    @Test
    void la_crl_de_la_racine_porte_les_ac_revoquees_avec_leur_motif() throws Exception {
        actions.executer(etape(NatureEtape.CRL_RACINE_SIGNEE, Map.of("numero", "7", "validite", "P1D", "fichier", "revocation.crl",
                "revocations", " 1f:2:2026-01-01T00:00:00Z\n 2a:0:2026-02-01T00:00:00Z ")));
        java.security.cert.X509CRL crl;
        try (var in = Files.newInputStream(dossier.resolve("revocation.crl"))) {
            crl = (java.security.cert.X509CRL) java.security.cert.CertificateFactory.getInstance("X.509").generateCRL(in);
        }
        var compromise = crl.getRevokedCertificate(BigInteger.valueOf(0x1f));
        assertThat(compromise.getRevocationDate().toInstant()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(compromise.getRevocationReason()).isEqualTo(java.security.cert.CRLReason.CA_COMPROMISE);
        assertThat(crl.getRevokedCertificate(BigInteger.valueOf(0x2a)).getRevocationReason()).as("motif non spécifié omis").isNull();
        assertThat(crl.getRevokedCertificates()).hasSize(2);
    }

    /** Les scripts d'exemple de l'exploitation (infra/ceremonie) se lisent, et leurs révocations sont recevables. */
    @Test
    void les_scripts_d_exemple_se_lisent_et_leurs_revocations_sont_recevables() throws Exception {
        List<Path> scripts;
        try (var fichiers = Files.list(Path.of("../infra/ceremonie"))) {
            scripts = fichiers.filter(f -> f.getFileName().toString().endsWith(".exemple.json") && !f.getFileName().toString().startsWith("participants")).toList();
        }
        assertThat(scripts).extracting(f -> f.getFileName().toString())
                .contains("creation-racine.exemple.json", "crl-semestrielle.exemple.json", "crl-revocation-ac.exemple.json");
        long revocations = 0;
        for (Path s : scripts) {
            for (EtapeScript e : DocumentsCeremonie.script(s).etapes()) {
                if (e.nature() == NatureEtape.CRL_RACINE_SIGNEE) {
                    revocations += ActionsX509Ceremonie.revocations(e, Instant.parse("2027-01-01T00:00:00Z")).size();
                }
            }
        }
        assertThat(revocations).as("le script hors cycle révoque une AC").isEqualTo(1);
    }

    @Test
    void sans_revocation_declaree_la_crl_de_la_racine_est_vide() {
        for (Map<String, String> p : List.<Map<String, String>>of(Map.of(), Map.of("revocations", "  "))) {
            assertThat(ActionsX509Ceremonie.revocations(etape(NatureEtape.CRL_RACINE_SIGNEE, p), Instant.EPOCH)).isEmpty();
        }
    }

    @Test
    void les_bornes_des_motifs_et_de_la_date_de_revocation() {
        Instant maintenant = Instant.parse("2026-12-06T12:00:00Z");
        var admises = ActionsX509Ceremonie.revocations(etape(NatureEtape.CRL_RACINE_SIGNEE, Map.of("revocations",
                "1:0:2026-12-06T12:00:00Z 2:6:2026-01-01T00:00:00Z 3:8:2026-01-01T00:00:00Z 4:10:2026-01-01T00:00:00Z")), maintenant);
        assertThat(admises).extracting(r -> r.numero().intValue(), r -> r.raison()).containsExactly(
                org.assertj.core.groups.Tuple.tuple(1, 0), org.assertj.core.groups.Tuple.tuple(2, 6),
                org.assertj.core.groups.Tuple.tuple(3, 8), org.assertj.core.groups.Tuple.tuple(4, 10));
        assertThat(admises.get(0).le()).isEqualTo(maintenant);
        for (String refusee : List.of("1:7:2026-01-01T00:00:00Z", "1:11:2026-01-01T00:00:00Z", "1:-1:2026-01-01T00:00:00Z",
                "0:1:2026-01-01T00:00:00Z", "-1:1:2026-01-01T00:00:00Z", "1:1:2026-12-06T12:00:00.001Z", "1:1", "zz:1:2026-01-01T00:00:00Z",
                "1:x:2026-01-01T00:00:00Z", "1:1:hier")) {
            assertThatThrownBy(() -> ActionsX509Ceremonie.revocations(etape(NatureEtape.CRL_RACINE_SIGNEE, Map.of("revocations", refusee)), maintenant))
                    .isInstanceOf(CeremonieRefusee.class).hasMessage("Étape etape : révocation « " + refusee + " » invalide.");
        }
    }

    @Test
    void une_demande_d_ac_doit_etre_une_demande_pkcs10_signee_par_sa_cle() throws Exception {
        Path certificat = dossier.resolve("racine.pem");
        assertThatThrownBy(() -> actions.executer(subordonnee(certificat.toString())))
                .hasMessage("Étape etape : « demande » n'est pas du type attendu.");
        assertThatThrownBy(() -> actions.executer(subordonnee(dossier.resolve("absente.csr").toString())))
                .hasMessage("Étape etape : fichier « demande » illisible.");
        var info = new CertificationRequestInfo(new X500Name("CN=Inconnue"), new SubjectPublicKeyInfo(
                new AlgorithmIdentifier(new ASN1ObjectIdentifier("1.2.3.4")), new byte[] {1, 2}), null);
        Path inconnue = ecrire("inconnue.csr", ca.vinaitsolution.vinasign.servicesconfiance.CeremonieDEssai.pem("CERTIFICATE REQUEST", new CertificationRequest(info,
                new AlgorithmIdentifier(new ASN1ObjectIdentifier("1.2.840.10045.4.3.2")), new DERBitString(new byte[] {0})).getEncoded()));
        assertThatThrownBy(() -> actions.executer(subordonnee(inconnue.toString())))
                .hasMessage("Étape etape : demande de certificat illisible.");
        var g = java.security.KeyPairGenerator.getInstance("EC");
        var vraie = g.generateKeyPair();
        var autre = g.generateKeyPair();
        var reelle = new org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder(new X500Name("CN=Usurpée"), vraie.getPublic())
                .build(new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withECDSA").build(autre.getPrivate()));
        Path usurpee = ecrire("usurpee.csr", ca.vinaitsolution.vinasign.servicesconfiance.CeremonieDEssai.pem("CERTIFICATE REQUEST", reelle.getEncoded()));
        assertThatThrownBy(() -> actions.executer(subordonnee(usurpee.toString())))
                .hasMessage("Étape etape : la demande n'est pas signée par sa clé.");
    }

    private static EtapeScript subordonnee(String demande) {
        return etape(NatureEtape.AC_SUBORDONNEE_SIGNEE, Map.of("profil", "ac-emettrice", "demande", demande, "sujet", "CN=AC", "fichier", "ac.pem"));
    }

    @Test
    void profil_inconnu_et_fichier_de_sortie_hors_du_dossier_sont_refuses() {
        assertThatThrownBy(() -> actions.executer(etape(NatureEtape.CRL_RACINE_SIGNEE, Map.of("numero", "5", "validite", "P1D",
                "fichier", "../evasion.crl")))).hasMessage("Étape etape : nom de fichier de sortie invalide.");
        var neuve = actions("racine-profil-" + UUID.randomUUID(), dossier, Optional.empty());
        assertThatThrownBy(() -> neuve.executer(etape(NatureEtape.RACINE_AUTO_SIGNEE, Map.of("profil", "inconnu", "sujet", "CN=R"))))
                .hasMessage("Étape etape : profil inconnu.");
    }

    @Test
    void un_depot_impossible_est_une_erreur_franche(@TempDir Path temporaire) throws Exception {
        var sansDossier = actions("racine-depot-" + UUID.randomUUID(), temporaire.resolve("absent"), Optional.empty());
        assertThatThrownBy(() -> sansDossier.executer(etape(NatureEtape.RACINE_AUTO_SIGNEE, Map.of("profil", "racine", "algorithme",
                "EC", "parametre", "secp256r1", "sujet", "CN=R", "fichier", "r.pem"))))
                .isInstanceOf(IllegalStateException.class).hasMessage("Dépôt de « r.pem » impossible.");
        assertThatThrownBy(() -> ActionsX509Ceremonie.x509(new byte[] {1})).isInstanceOf(IllegalStateException.class)
                .hasMessage("Certificat produit illisible.");
        ProcesVerbal pv = new ProcesVerbal("s", "1", "e", ModeCeremonie.REPETITION, Instant.EPOCH, Instant.EPOCH, List.of(), List.of());
        assertThatThrownBy(() -> new ArchivePvFichiers(temporaire.resolve("absent"), "SHA-256", actions::signataire).deposer(pv))
                .isInstanceOf(IllegalStateException.class).hasMessage("Procès-verbal impossible à signer ou à déposer.");
    }

    @Test
    void le_module_refuse_une_generation_invalide_une_etiquette_prise_ou_absente() {
        ModuleRacine m = ModuleRacine.ouvrir(module, JetonSoftHsm.PIN.toCharArray(), "absente-" + UUID.randomUUID());
        assertThatThrownBy(() -> m.generer("EC", "courbe-inconnue")).hasMessage("Génération de la clé « EC courbe-inconnue » refusée par le module.");
        assertThatThrownBy(() -> m.generer("RSA", "deux-mille")).hasMessage("Génération de la clé « RSA deux-mille » refusée par le module.");
        // Deux tailles et deux courbes : la valeur par défaut a changé avec le JDK (RSA 3072 et P-384 depuis le JDK 20) ;
        // l'une des deux diffère toujours du défaut, si bien que la valeur demandée est réellement éprouvée.
        for (int taille : new int[] {2048, 3072}) {
            assertThat(((java.security.interfaces.RSAPublicKey) m.generer("RSA", String.valueOf(taille)).getPublic()).getModulus().bitLength())
                    .isEqualTo(taille);
        }
        assertThat(((java.security.interfaces.ECPublicKey) m.generer("EC", "secp384r1").getPublic()).getParams().getCurve().getField()
                .getFieldSize()).isEqualTo(384);
        assertThat(((java.security.interfaces.ECPublicKey) m.generer("EC", "secp256r1").getPublic()).getParams().getCurve().getField()
                .getFieldSize()).isEqualTo(256);
        assertThatThrownBy(m::existante).hasMessageStartingWith("Aucune clé d'étiquette « absente-");
        assertThatThrownBy(() -> ModuleRacine.operer("Refus du module.", () -> {
            throw new GeneralSecurityException("x");
        })).isInstanceOf(CeremonieRefusee.class).hasMessage("Refus du module.");
        assertThatThrownBy(() -> ModuleRacine.ouvrir(dossier.resolve("absent.cfg"), "pin".toCharArray(), "e"))
                .hasMessage("Module PKCS#11 inaccessible.");
        char[] pin = JetonSoftHsm.PIN.toCharArray();
        ModuleRacine.ouvrir(module, pin, "e");
        assertThat(pin).containsOnly('\0');
    }

    @Test
    void une_etiquette_deja_prise_n_est_jamais_ecrasee() throws Exception {
        String etiquette = "racine-unique-" + UUID.randomUUID();
        actions(etiquette, dossier, Optional.empty()).executer(etape(NatureEtape.RACINE_AUTO_SIGNEE, Map.of("profil", "racine",
                "algorithme", "EC", "parametre", "secp256r1", "sujet", "CN=Unique", "fichier", "unique.pem")));
        assertThatThrownBy(() -> actions(etiquette, dossier, Optional.empty()).executer(etape(NatureEtape.RACINE_AUTO_SIGNEE,
                Map.of("profil", "racine", "algorithme", "EC", "parametre", "secp256r1", "sujet", "CN=Doublon", "fichier", "doublon.pem"))))
                .hasMessage("L'étiquette « " + etiquette + " » désigne déjà une clé du module.");
    }

    @Test
    void les_documents_illisibles_ou_incomplets_sont_refuses() throws Exception {
        assertThatThrownBy(() -> DocumentsCeremonie.script(dossier.resolve("absent.json"))).hasMessage("« absent.json » illisible.");
        Path incomplet = ecrire("incomplet.json", "{\"code\": \"s\", \"version\": \"1\", \"roleTemoin\": \"t\"}");
        assertThatThrownBy(() -> DocumentsCeremonie.script(incomplet)).hasMessage("« incomplet.json » incomplet.");
        Path invalide = ecrire("invalide.json", "[{\"identifiant\": \"p\", \"nom\": \"Nom\", \"roles\": []}]");
        assertThatThrownBy(() -> DocumentsCeremonie.participants(invalide)).hasMessage("Le participant p ne tient aucun rôle.");
        Path sansProfil = ecrire("vide.yml", "autre: 1\n");
        assertThatThrownBy(() -> DocumentsCeremonie.profils(sansProfil)).hasMessage("« vide.yml » ne déclare aucun profil.");
        assertThatThrownBy(() -> DocumentsCeremonie.profils(dossier.resolve("absent.yml"))).hasMessage("« absent.yml » illisible.");
        assertThatThrownBy(() -> DocumentsCeremonie.procesVerbal(dossier.resolve("absent.txt"))).hasMessage("« absent.txt » illisible.");
        Path pasUnCertificat = ecrire("faux.pem", "rien");
        assertThatThrownBy(() -> DocumentsCeremonie.certificat(pasUnCertificat)).hasMessage("« faux.pem » : certificat illisible.");
        assertThat(DocumentsCeremonie.profils(ca.vinaitsolution.vinasign.servicesconfiance.CeremonieDEssai.PROFILS)).containsKeys("racine", "ac-emettrice", "tsa");
    }

    @Test
    void la_console_arrete_la_ceremonie_si_la_saisie_cesse_ou_echoue() {
        var etape = etape(NatureEtape.MANUELLE, Map.of());
        StringWriter sortie = new StringWriter();
        var vide = new OfficiantsConsole(new BufferedReader(new StringReader("")), new PrintWriter(new BufferedWriter(sortie)));
        assertThatThrownBy(() -> vide.attester(etape, "r")).hasMessage("Saisie interrompue : cérémonie arrêtée.");
        assertThat(sortie.toString()).contains("Étape etape — Étape d'essai", "Résultat : r", "Exécutant (officier) : ");
        Reader enPanne = new Reader() {
            @Override
            public int read(char[] tampon, int debut, int longueur) throws IOException {
                throw new IOException("panne");
            }

            @Override
            public void close() {
            }
        };
        assertThatThrownBy(() -> new OfficiantsConsole(new BufferedReader(enPanne), new PrintWriter(new StringWriter())).attester(etape, "r"))
                .hasMessage("Console illisible : cérémonie arrêtée.");
        var saisie = new OfficiantsConsole(new BufferedReader(new StringReader("  o  \n t \n")), new PrintWriter(new StringWriter()));
        assertThat(saisie.attester(etape, "r")).isEqualTo(new ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port
                .Officiants.Attestation("o", "t"));
        StringWriter refus = new StringWriter();
        new OfficiantsConsole(new BufferedReader(new StringReader("")), new PrintWriter(new BufferedWriter(refus))).signaler("motif");
        assertThat(refus.toString()).isEqualTo("Refusé : motif" + System.lineSeparator());
    }

    @Test
    void le_condenseur_absent_est_une_erreur_franche() {
        assertThatThrownBy(() -> Empreintes.condenseur("SHA-999")).isInstanceOf(IllegalStateException.class).hasMessageContaining("SHA-999");
    }
}
