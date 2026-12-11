package ca.vinaitsolution.vinasign.servicesconfiance;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Service complet sur une base réelle (PostgreSQL, schéma propre) et ses deux connecteurs. La base et les certificats
 * sont partagés par toutes les classes d'essai : le contexte Spring l'est donc aussi (même configuration).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class ServiceEssai {

    protected static final PostgreSQLContainer BASE = new PostgreSQLContainer("postgres:17")
            .withInitScript("provisionnement-essai.sql");

    public static final CertificatsDEssai CERTIFICATS;
    public static final JetonSoftHsm TSA;
    /** AC « Signatures » d'essai, clé dans le module, émise par l'AC d'essai : le service en ligne émet avec elle. */
    public static final JetonSoftHsm AC_SIGNATURES;
    /** Délégué OCSP de l'AC « Signatures » d'essai, émis par la fabrique du service (profil délégué OCSP). */
    public static final JetonSoftHsm OCSP_SIGNATURES;
    /** Politique d'essai sous le PEN de documentation (RFC 5612), comme le spike VS-150. */
    public static final String POLITIQUE = "1.3.6.1.4.1.32473.1.2";
    /** Politique de certification d'essai publiée sous le code « pc » : seul l'en-tête PDF est contrôlé. */
    public static final String POLITIQUE_VERSION = "1.0";
    public static final String POLITIQUE_PDF = "%PDF-1.7\n% Politique de certification ESSAI\n%%EOF\n";
    /** Faux chronyc du contexte : synchronisé sur trois sources NTS, borne d'erreur de 0,5 ms. */
    public static final ChronyDEssai CHRONY = ChronyDEssai.synchronisee(3, "0.000500000");
    /** Publication interne du plan de compromission (VS-206) : les incidents sur une clé y renvoient. */
    public static final String PLAN_COMPROMISSION = "https://exploitation.exemple.ca/plan-compromission";

    static {
        BASE.start();
        try {
            CERTIFICATS = new CertificatsDEssai();
            TSA = new JetonSoftHsm("EC", false);
            var certificatTsa = CERTIFICATS.tsa(TSA.paire.getPublic(), true);
            TSA.associer(certificatTsa, CERTIFICATS.ac.certificat());
            CERTIFICATS.ecrireChaine("tsa-chaine.pem", certificatTsa, CERTIFICATS.ac.certificat());
            AC_SIGNATURES = new JetonSoftHsm("EC", false);
            var certificatAc = CERTIFICATS.acSubordonnee(AC_SIGNATURES.paire.getPublic(), "AC Signatures ESSAI");
            AC_SIGNATURES.associer(certificatAc, CERTIFICATS.ac.certificat());
            CERTIFICATS.ecrireChaine("ac-signatures.pem", certificatAc, CERTIFICATS.ac.certificat());
            OCSP_SIGNATURES = new JetonSoftHsm("EC", false);
            var delegue = DelegueOcspDEssai.emettre(AC_SIGNATURES, certificatAc, OCSP_SIGNATURES.paire.getPublic());
            OCSP_SIGNATURES.associer(delegue, certificatAc);
            CERTIFICATS.ecrireChaine("ocsp-signatures.pem", delegue, certificatAc);
            java.nio.file.Files.writeString(CERTIFICATS.fichier("pc.pdf"), POLITIQUE_PDF);
            // Manifeste de publication (publier.sh, VS-200) : version et date annoncées pour la page publique des ancres.
            java.nio.file.Files.writeString(CERTIFICATS.fichier("politiques.sha256"), java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256").digest(POLITIQUE_PDF.getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
                    + "  pc.pdf  version " + POLITIQUE_VERSION + "  date 2027-05-28\n");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registre) {
        registre.add("spring.datasource.url", () -> BASE.getJdbcUrl() + "&currentSchema=confiance");
        registre.add("spring.datasource.username", BASE::getUsername);
        registre.add("spring.datasource.password", BASE::getPassword);
        registre.add("spring.ssl.bundle.pem.interne.keystore.certificate", () -> CERTIFICATS.fichier("serveur.pem").toUri().toString());
        registre.add("spring.ssl.bundle.pem.interne.keystore.private-key", () -> CERTIFICATS.fichier("serveur-cle.pem").toUri().toString());
        registre.add("spring.ssl.bundle.pem.interne.truststore.certificate", () -> CERTIFICATS.fichier("ac.pem").toUri().toString());
        registre.add("vinasign.confiance.exposition.port-public", () -> "0");
        registre.add("vinasign.confiance.exposition.clients-autorises", () -> CertificatsDEssai.CLIENT_AUTORISE);
        registre.add("vinasign.confiance.horodatage.politique", () -> POLITIQUE);
        registre.add("vinasign.confiance.horodatage.horloge-non-surveillee-toleree", () -> "true");
        // Horloge surveillée par le faux chronyc : relevée au démarrage, puis par les essais eux-mêmes.
        registre.add("vinasign.confiance.horodatage.horloge.chronyc", CHRONY.chronyc::toString);
        registre.add("vinasign.confiance.horodatage.horloge.releve", () -> "P1D");
        registre.add("vinasign.confiance.horodatage.module-pkcs11", () -> TSA.configuration.toString());
        registre.add("vinasign.confiance.horodatage.pin", () -> JetonSoftHsm.PIN);
        registre.add("vinasign.confiance.horodatage.unites.courante.etiquette", () -> TSA.etiquette);
        registre.add("vinasign.confiance.horodatage.unites.courante.chaine", () -> CERTIFICATS.fichier("tsa-chaine.pem").toString());
        // Le certificat d'essai de la TSA vit un jour : la clé signe douze heures.
        registre.add("vinasign.confiance.horodatage.usage-cle", () -> "PT12H");
        registre.add("vinasign.confiance.autorite.module-pkcs11", () -> AC_SIGNATURES.configuration.toString());
        registre.add("vinasign.confiance.autorite.pin", () -> JetonSoftHsm.PIN);
        registre.add("vinasign.confiance.autorite.autorites.signatures.etiquette", () -> AC_SIGNATURES.etiquette);
        registre.add("vinasign.confiance.autorite.autorites.signatures.certificat",
                () -> CERTIFICATS.fichier("ac-signatures.pem").toString());
        registre.add("vinasign.confiance.autorite.autorites.signatures.condensat", () -> "SHA-256");
        registre.add("vinasign.confiance.publication.adresse", () -> "http://pki.exemple.ca");
        registre.add("vinasign.confiance.publication.certificats.racine", () -> CERTIFICATS.fichier("ac.pem").toString());
        registre.add("vinasign.confiance.publication.politiques.pc", () -> CERTIFICATS.fichier("pc.pdf").toString());
        registre.add("vinasign.confiance.autorite.profils.tsa.politique", () -> POLITIQUE);
        registre.add("vinasign.confiance.statut.module-pkcs11", () -> OCSP_SIGNATURES.configuration.toString());
        registre.add("vinasign.confiance.statut.pin", () -> JetonSoftHsm.PIN);
        registre.add("vinasign.confiance.statut.repondeurs.signatures.etiquette", () -> OCSP_SIGNATURES.etiquette);
        registre.add("vinasign.confiance.statut.repondeurs.signatures.chaine",
                () -> CERTIFICATS.fichier("ocsp-signatures.pem").toString());
        // CRL : la vérification planifiée ne passe jamais pendant les essais, qui publient eux-mêmes (CrlDEssai).
        registre.add("vinasign.confiance.crl.verification", () -> "P1D");
        // Ancrage du journal (VS-155) : jamais planifié pendant les essais, qui ancrent eux-mêmes (AncrerJournal).
        registre.add("vinasign.confiance.journal.ancrage.periode", () -> "P1D");
        registre.add("vinasign.confiance.journal.ancrage.premier", () -> "P1D");
        // Sondes du statut (VS-182) : jamais planifiées pendant les essais, qui les passent eux-mêmes.
        registre.add("vinasign.confiance.sondes.intervalle", () -> "P1D");
        registre.add("vinasign.confiance.sondes.premier", () -> "P1D");
        registre.add("vinasign.confiance.crl.autorites.signatures.periode", () -> CrlDEssai.PERIODE.toString());
        registre.add("vinasign.confiance.crl.autorites.signatures.validite", () -> "PT1H");
        // L'AC d'essai vit un jour : une validité de trois ans serait refusée (jamais tronquée).
        registre.add("vinasign.confiance.autorite.profils.tsa.validite", () -> "PT1H");
        registre.add("vinasign.confiance.autorite.profils.cachet-organisation.validite", () -> "PT1H");
        registre.add("vinasign.confiance.enregistrement.admissibles.signatures", () -> "cachet-organisation");
        registre.add("vinasign.confiance.enregistrement.individuel.admissibles.signatures", () -> "certificat-individuel");
        registre.add("vinasign.confiance.enregistrement.individuel.assurances", () -> "substantiel,eleve");
        registre.add("vinasign.confiance.incidents.plan-compromission", () -> PLAN_COMPROMISSION);
    }

    @LocalServerPort
    protected int portInterne;

    protected HttpResponse<String> interne(HttpClient client, String chemin) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("https://localhost:" + portInterne + chemin)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> interne(String chemin) throws Exception {
        return interne(CERTIFICATS.client(CERTIFICATS.autorise), chemin);
    }
}
