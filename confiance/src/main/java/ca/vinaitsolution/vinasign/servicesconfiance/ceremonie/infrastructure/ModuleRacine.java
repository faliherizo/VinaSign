package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import java.io.IOException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.InvalidParameterException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Module de la racine pendant la cérémonie (VS-154). La clé de la racine y est générée par l'outil, selon les
 * attributs du fichier de configuration du module (jeton, sensible, non extractible), puis enregistrée sous son étiquette
 * avec son certificat auto-signé : SunPKCS11 ne désigne une clé par étiquette qu'avec un certificat. Une cérémonie
 * ultérieure (CRL semestrielle, nouvelle AC) la rouvre par cette étiquette.
 */
public final class ModuleRacine {

    private static final Pattern TAILLE = Pattern.compile("[0-9]{4}");

    private final Provider module;
    private final KeyStore jeton;
    private final String etiquette;

    private ModuleRacine(Provider module, KeyStore jeton, String etiquette) {
        this.module = module;
        this.jeton = jeton;
        this.etiquette = etiquette;
    }

    public static ModuleRacine ouvrir(Path configuration, char[] pin, String etiquette) {
        try {
            Provider module = Security.getProvider("SunPKCS11").configure(configuration.toString());
            KeyStore jeton = KeyStore.getInstance("PKCS11", module);
            jeton.load(null, pin);
            return new ModuleRacine(module, jeton, etiquette);
        } catch (GeneralSecurityException | IOException | InvalidParameterException e) {
            throw new CeremonieRefusee("Module PKCS#11 inaccessible.");
        } finally {
            Arrays.fill(pin, '\0');
        }
    }

    /** Paire générée dans le module : EC (courbe nommée, ex. secp384r1) ou RSA (taille en bits, ex. 3072). */
    public KeyPair generer(String algorithme, String parametre) {
        String refus = "Génération de la clé « " + algorithme + " " + parametre + " » refusée par le module.";
        if (!"EC".equals(algorithme) && !TAILLE.matcher(parametre).matches()) {
            throw new CeremonieRefusee(refus);
        }
        return operer(refus, () -> {
            KeyPairGenerator generateur = KeyPairGenerator.getInstance(algorithme, module);
            if ("EC".equals(algorithme)) {
                generateur.initialize(new ECGenParameterSpec(parametre));
            } else {
                generateur.initialize(Integer.parseInt(parametre));
            }
            return generateur.generateKeyPair();
        });
    }

    public ClePkcs11 verifiee(PrivateKey cle) {
        return ClePkcs11.verifiee(module, cle);
    }

    public void enregistrer(PrivateKey cle, X509Certificate certificat) {
        ModuleRacine.<Void>operer("Enregistrement de la clé de la racine impossible.", () -> {
            if (jeton.containsAlias(etiquette)) {
                throw new CeremonieRefusee("L'étiquette « " + etiquette + " » désigne déjà une clé du module.");
            }
            jeton.setKeyEntry(etiquette, cle, null, new Certificate[] {certificat});
            return null;
        });
    }

    public ClePkcs11 existante() {
        Object cle = operer("Clé d'étiquette « " + etiquette + " » illisible.", () -> jeton.getKey(etiquette, null));
        if (!(cle instanceof PrivateKey privee)) {
            throw new CeremonieRefusee("Aucune clé d'étiquette « " + etiquette + " » dans le module.");
        }
        return verifiee(privee);
    }

    @FunctionalInterface
    interface Operation<T> {
        T faire() throws GeneralSecurityException;
    }

    /** Toute opération du module refusée arrête la cérémonie, avec le motif donné. */
    static <T> T operer(String echec, Operation<T> operation) {
        try {
            return operation.faire();
        } catch (GeneralSecurityException refus) {
            throw new CeremonieRefusee(echec);
        }
    }
}
