package ca.vinaitsolution.vinasign.servicesconfiance;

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
 * Clé d'essai générée dans SoftHSM2 : un seul jeton par JVM (SoftHSM2 fige ses emplacements au premier chargement du
 * module), une étiquette unique par clé, puis le certificat associé par {@link #associer}. SoftHSM2 doit être installé
 * (apt softhsm2, brew softhsm) : son absence fait échouer l'essai, jamais l'ignorer. Même principe que la plateforme
 * (VS-152), sans en dépendre.
 */
public final class JetonSoftHsm {

    public static final String PIN = "1234-essai";
    private static final List<String> BIBLIOTHEQUES = List.of("/usr/lib/softhsm/libsofthsm2.so",
            "/usr/lib/x86_64-linux-gnu/softhsm/libsofthsm2.so", "/usr/local/lib/softhsm/libsofthsm2.so",
            "/opt/homebrew/lib/softhsm/libsofthsm2.so");
    private static Integer emplacement;

    public final String etiquette = "cle-" + UUID.randomUUID().toString().substring(0, 8);
    public final Path configuration;
    public final KeyPair paire;
    public final Provider module;
    private final KeyStore jeton;

    /** @param extractible vrai : clé exportable et non sensible, pour éprouver le refus */
    public JetonSoftHsm(String algorithme, boolean extractible) throws Exception {
        this(algorithme, !extractible, extractible);
    }

    /** Attributs indépendants : une clé non sensible mais non extractible doit aussi être refusée. */
    public JetonSoftHsm(String algorithme, boolean sensible, boolean extractible) throws Exception {
        this(algorithme, "EC".equals(algorithme) ? "secp256r1" : "2048", sensible, extractible);
    }

    /** Clé non extractible d'une courbe ou d'une taille donnée : P-384 pour une racine, RSA 3072… */
    public static JetonSoftHsm cle(String algorithme, String parametre) throws Exception {
        return new JetonSoftHsm(algorithme, parametre, true, false);
    }

    private JetonSoftHsm(String algorithme, String parametre, boolean sensible, boolean extractible) throws Exception {
        Path dossier = preparer();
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
                """.formatted(etiquette, bibliotheque(), emplacement(), sensible, extractible), StandardCharsets.UTF_8);
        module = Security.getProvider("SunPKCS11").configure(configuration.toString());
        jeton = KeyStore.getInstance("PKCS11", module);
        jeton.load(null, PIN.toCharArray());
        KeyPairGenerator generateur = KeyPairGenerator.getInstance(algorithme, module);
        if ("EC".equals(algorithme)) {
            generateur.initialize(new ECGenParameterSpec(parametre));
        } else {
            generateur.initialize(Integer.parseInt(parametre));
        }
        paire = generateur.generateKeyPair();
    }

    /** Écrit la clé sous son étiquette avec sa chaîne (SunPKCS11 : une paire générée n'a pas d'étiquette avant cela). */
    public JetonSoftHsm associer(X509Certificate... chaine) throws Exception {
        jeton.setKeyEntry(etiquette, paire.getPrivate(), null, (Certificate[]) chaine);
        return this;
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
            Process p = new ProcessBuilder("softhsm2-util", "--init-token", "--free", "--label",
                    "vs-confiance-" + ProcessHandle.current().pid(), "--pin", PIN, "--so-pin", "5678-essai")
                    .redirectErrorStream(true).start();
            String sortie = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            Matcher m = Pattern.compile("slot (\\d+)").matcher(sortie);
            if (p.waitFor() != 0 || !m.find()) {
                throw new IllegalStateException("Initialisation du jeton SoftHSM2 impossible : " + sortie);
            }
            emplacement = Integer.parseInt(m.group(1));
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
}
