package ca.vinaitsolution.vinasign.spike.icp;

import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Provider;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;

/**
 * Accès au module cryptographique par PKCS#11 (SunPKCS11). Les attributs de génération (CKA_TOKEN, CKA_SENSITIVE,
 * CKA_EXTRACTABLE=false) sont fixés par le fichier de configuration : c'est le module, et non le code, qui garantit
 * qu'une clé privée ne sort jamais.
 */
final class Hsm {

    private final Provider fournisseur;

    Hsm(Path configuration, char[] pin) throws Exception {
        fournisseur = Security.getProvider("SunPKCS11").configure(configuration.toString());
        Security.addProvider(fournisseur);
        KeyStore magasin = KeyStore.getInstance("PKCS11", fournisseur);
        magasin.load(null, pin);
    }

    Provider fournisseur() {
        return fournisseur;
    }

    KeyPair paireEc(String courbe) throws Exception {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("EC", fournisseur);
        generateur.initialize(new ECGenParameterSpec(courbe));
        return generateur.generateKeyPair();
    }
}
