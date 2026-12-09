package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11;

import java.io.IOException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.InvalidParameterException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.util.Arrays;

/**
 * Clé privée dans un module PKCS#11 (HSM de Vina, SoftHSM2 en laboratoire et en CI), désignée par son étiquette. Le
 * fournisseur est propre à la clé, jamais inscrit dans la liste globale de la JVM. Une clé extractible ou non sensible
 * est refusée au démarrage : le JDK n'expose ces attributs que dans la description de sa clé PKCS#11, et le test de
 * refus fige ce comportement.
 *
 * <p>Reprend l'adaptateur de la plateforme (VS-152) sans en dépendre : les deux déployables restent séparés.
 */
public record ClePkcs11(Provider module, PrivateKey cle) {

    public static ClePkcs11 ouvrir(Path configuration, char[] pin, String etiquette) {
        try {
            Provider module = Security.getProvider("SunPKCS11").configure(configuration.toString());
            KeyStore jeton = KeyStore.getInstance("PKCS11", module);
            jeton.load(null, pin);
            if (!(jeton.getKey(etiquette, null) instanceof PrivateKey cle)) {
                throw new IllegalStateException("Aucune clé privée d'étiquette « " + etiquette + " » dans le module.");
            }
            return new ClePkcs11(module, exigerNonExtractible(cle));
        } catch (GeneralSecurityException | IOException | InvalidParameterException e) {
            throw new IllegalStateException("Module PKCS#11 inaccessible.", e);
        } finally {
            if (pin != null) {
                Arrays.fill(pin, '\0');
            }
        }
    }

    /** Clé du module obtenue autrement que par son étiquette (générée en cérémonie, VS-154) : mêmes exigences. */
    public static ClePkcs11 verifiee(Provider module, PrivateKey cle) {
        return new ClePkcs11(module, exigerNonExtractible(cle));
    }

    static PrivateKey exigerNonExtractible(PrivateKey cle) {
        // Le JDK décrit « sensitive » ou « not sensitive », « extractable » ou « unextractable » : chercher « sensitive »
        // seul accepterait une clé non sensible.
        String attributs = cle.toString();
        if (cle.getEncoded() != null || attributs.contains("not sensitive") || !attributs.contains("unextractable")) {
            throw new IllegalStateException("Clé extractible ou non sensible : refusée.");
        }
        return cle;
    }

    @Override
    public String toString() {
        return "ClePkcs11[" + module.getName() + "]";
    }
}
