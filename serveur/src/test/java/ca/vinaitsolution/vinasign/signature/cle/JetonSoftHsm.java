package ca.vinaitsolution.vinasign.signature.cle;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Provider;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Clé d'essai dans SoftHSM2 (VS-152) : un seul jeton par JVM, initialisé par softhsm2-util dans target/softhsm (variable
 * SOFTHSM2_CONF posée par Surefire) avant le premier chargement du module, car SoftHSM2 fige ses emplacements à
 * l'initialisation ; chaque essai y génère sa propre clé, sous une étiquette unique, et y associe son certificat. Le module est chargé dans la JVM
 * des tests (PKCS#11 est une bibliothèque native) : SoftHSM2 doit être installé sur la machine (apt softhsm2, brew softhsm).
 * Son absence fait échouer l'essai, jamais l'ignorer.
 */
public final class JetonSoftHsm {

    public static final String PIN = "1234-essai";
    private static final List<String> BIBLIOTHEQUES = List.of("/usr/lib/softhsm/libsofthsm2.so",
            "/usr/lib/x86_64-linux-gnu/softhsm/libsofthsm2.so", "/usr/local/lib/softhsm/libsofthsm2.so",
            "/opt/homebrew/lib/softhsm/libsofthsm2.so");

    public final Path configuration;
    private static Integer emplacement;

    public final String etiquette = "cachet-" + UUID.randomUUID().toString().substring(0, 8);
    public final X509Certificate certificat;

    /**
     * @param algorithme  EC ou RSA
     * @param extractible vrai : clé générée exportable et non sensible, pour éprouver le refus
     */
    public JetonSoftHsm(String algorithme, boolean extractible) throws Exception {
        this(algorithme, !extractible, extractible);
    }

    /** Attributs indépendants : une clé non sensible mais non extractible doit aussi être refusée. */
    public JetonSoftHsm(String algorithme, boolean sensible, boolean extractible) throws Exception {
        Path dossier = preparer();
        int emplacement = emplacement();
        configuration = dossier.resolve(etiquette + ".cfg");
        Files.writeString(configuration, """
                name = %s
                library = %s
                slot = %d
                attributes(generate, CKO_PRIVATE_KEY, *) = {
                  CKA_TOKEN = true
                  CKA_PRIVATE = true
                  CKA_SENSITIVE = %s
                  CKA_EXTRACTABLE = %s
                }
                attributes(generate, CKO_PUBLIC_KEY, *) = {
                  CKA_TOKEN = true
                }
                """.formatted(etiquette, bibliotheque(), emplacement, sensible, extractible), StandardCharsets.UTF_8);
        Provider module = Security.getProvider("SunPKCS11").configure(configuration.toString());
        KeyStore jeton = KeyStore.getInstance("PKCS11", module);
        jeton.load(null, PIN.toCharArray());
        KeyPairGenerator generateur = KeyPairGenerator.getInstance(algorithme, module);
        if ("EC".equals(algorithme)) {
            generateur.initialize(new ECGenParameterSpec("secp256r1"));
        } else {
            generateur.initialize(2048);
        }
        KeyPair paire = generateur.generateKeyPair();
        certificat = Certificats.pour(paire.getPublic());
        jeton.setKeyEntry(etiquette, paire.getPrivate(), null, new Certificate[] { certificat });
    }

    /**
     * Configuration SunPKCS11 du jeton d'essai sans clé pré-générée, pour un adaptateur qui génère lui-même ses clés
     * (cachets d'organisation, VS-171) : mêmes attributs de génération qu'un module de production.
     */
    public static Path module(String nom, boolean sensible, boolean extractible) throws Exception {
        Path dossier = preparer();
        Path configuration = dossier.resolve(nom + "-" + UUID.randomUUID().toString().substring(0, 8) + ".cfg");
        Files.writeString(configuration, """
                name = %s
                library = %s
                slot = %d
                attributes(generate, CKO_PRIVATE_KEY, *) = {
                  CKA_TOKEN = true
                  CKA_PRIVATE = true
                  CKA_SENSITIVE = %s
                  CKA_EXTRACTABLE = %s
                }
                attributes(generate, CKO_PUBLIC_KEY, *) = {
                  CKA_TOKEN = true
                }
                """.formatted(nom, bibliotheque(), emplacement(), sensible, extractible), StandardCharsets.UTF_8);
        return configuration;
    }

    public static String bibliotheque() {
        String imposee = System.getenv("VINASIGN_PKCS11_BIBLIOTHEQUE");
        if (imposee != null && !imposee.isBlank()) {
            return imposee;
        }
        return BIBLIOTHEQUES.stream().filter(b -> Files.exists(Path.of(b))).findFirst().orElseThrow(() -> new IllegalStateException(
                "SoftHSM2 introuvable : l'installer (apt install softhsm2, brew install softhsm) ou poser VINASIGN_PKCS11_BIBLIOTHEQUE."));
    }

    private static synchronized int emplacement() throws Exception {
        if (emplacement == null) {
            emplacement = initialiser("vs-essai-" + ProcessHandle.current().pid());
        }
        return emplacement;
    }

    private static synchronized Path preparer() throws Exception {
        String conf = System.getenv("SOFTHSM2_CONF");
        if (conf == null) {
            throw new IllegalStateException("SOFTHSM2_CONF absent : lancer les tests par Maven (Surefire le pose).");
        }
        Path fichier = Path.of(conf);
        Path jetons = fichier.resolveSibling("jetons");
        Files.createDirectories(jetons);
        if (!Files.exists(fichier)) {
            Files.writeString(fichier, "directories.tokendir = " + jetons + "\nobjectstore.backend = file\nlog.level = ERROR\n");
        }
        return fichier.getParent();
    }

    private static int initialiser(String libelle) throws Exception {
        Process p = new ProcessBuilder("softhsm2-util", "--init-token", "--free", "--label", libelle, "--pin", PIN,
                "--so-pin", "5678-essai").redirectErrorStream(true).start();
        String sortie = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("slot (\\d+)").matcher(sortie);
        if (p.waitFor() != 0 || !m.find()) {
            throw new IllegalStateException("Initialisation du jeton SoftHSM2 impossible : " + sortie);
        }
        return Integer.parseInt(m.group(1));
    }
}
