package ca.vinaitsolution.vinasign.servicesconfiance;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure.LancementCeremonie;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;

/**
 * Cérémonie d'essai (VS-154) : module SoftHSM2, demande PKCS#10 de l'AC « Signatures », participants et script de
 * création de la racine, profils de la configuration du service.
 */
public final class CeremonieDEssai {

    public static final Path PROFILS = Path.of("src/main/resources/application.yml");
    public final Instant maintenant = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    public final Clock horloge = Clock.fixed(maintenant, ZoneOffset.UTC);
    /** Configuration du module d'essai (emplacement initialisé, clés sensibles et non extractibles). */
    public final Path module;
    public final Path dossier;
    public final Path demande;

    public CeremonieDEssai() throws Exception {
        module = new JetonSoftHsm("EC", false).configuration;
        dossier = Files.createTempDirectory("ceremonie");
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(256);
        KeyPair ac = g.generateKeyPair();
        var csr = new JcaPKCS10CertificationRequestBuilder(new X500Name("CN=Demande AC Signatures"), ac.getPublic())
                .build(new JcaContentSignerBuilder("SHA256withECDSA").build(ac.getPrivate()));
        demande = ecrire("ac-signatures.csr", pem("CERTIFICATE REQUEST", csr.getEncoded()));
    }

    public static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder().encodeToString(der) + "\n-----END " + type + "-----\n";
    }

    public Path ecrire(String nom, String contenu) throws Exception {
        return Files.writeString(dossier.resolve(nom), contenu);
    }

    public Path participants() throws Exception {
        return ecrire("participants.json", """
                [{"identifiant": "maitre", "nom": "Maître de cérémonie ESSAI", "roles": ["maitre-de-ceremonie"]},
                 {"identifiant": "officier", "nom": "Officier de sécurité ESSAI", "roles": ["officier-securite"]},
                 {"identifiant": "temoin-1", "nom": "Témoin ESSAI", "roles": ["temoin"]}]""");
    }

    public Path scriptCreation() throws Exception {
        return ecrire("creation-racine.json", """
                {"code": "creation-racine", "version": "1", "roleTemoin": "temoin", "etapes": [
                  {"code": "poste-hors-ligne", "libelle": "Constater le poste hors ligne et le module scellé", "nature": "MANUELLE",
                   "role": "maitre-de-ceremonie", "parametres": {}},
                  {"code": "racine", "libelle": "Générer la clé de la racine et l'auto-signer", "nature": "RACINE_AUTO_SIGNEE",
                   "role": "officier-securite", "parametres": {"profil": "racine", "algorithme": "EC", "parametre": "secp384r1",
                   "sujet": "CN=Racine Vina ESSAI,O=Vina IT Solution,C=CA", "fichier": "racine.pem"}},
                  {"code": "ac-signatures", "libelle": "Signer l'AC Signatures", "nature": "AC_SUBORDONNEE_SIGNEE",
                   "role": "officier-securite", "parametres": {"profil": "ac-emettrice", "demande": "%s",
                   "sujet": "CN=AC Signatures Vina ESSAI,O=Vina IT Solution,C=CA", "fichier": "ac-signatures.pem"}},
                  {"code": "crl-racine", "libelle": "Signer la première CRL de la racine", "nature": "CRL_RACINE_SIGNEE",
                   "role": "officier-securite", "parametres": {"numero": "1", "validite": "P183D", "fichier": "racine.crl"}}]}
                """.formatted(demande));
    }

    /**
     * Officiants : une attestation refusée (le témoin se déclare exécutant), puis les bonnes. La sortie est tamponnée comme
     * une vraie console : une annonce non vidée n'est jamais vue.
     */
    public static LancementCeremonie.Console console(StringWriter sortie) {
        String saisies = "temoin-1\ntemoin-1\nmaitre\ntemoin-1\n" + "officier\ntemoin-1\n".repeat(3);
        return new LancementCeremonie.Console(new BufferedReader(new StringReader(saisies)), new PrintWriter(new BufferedWriter(sortie)));
    }

    public LancementCeremonie.Arguments arguments(String etiquette, Path sortie, String mode, String... autres) throws Exception {
        String[] base = {"--script=" + scriptCreation(), "--participants=" + participants(), "--profils=" + PROFILS, "--module=" + module,
                "--etiquette=" + etiquette, "--condensat=SHA-384", "--racine=racine", "--sortie=" + sortie, "--mode=" + mode};
        String[] tous = Arrays.copyOf(base, base.length + autres.length);
        System.arraycopy(autres, 0, tous, base.length, autres.length);
        return LancementCeremonie.Arguments.lire(tous);
    }
}
