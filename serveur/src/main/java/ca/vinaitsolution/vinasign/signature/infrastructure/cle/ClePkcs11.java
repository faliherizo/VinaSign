package ca.vinaitsolution.vinasign.signature.infrastructure.cle;

import ca.vinaitsolution.vinasign.commun.domain.OperationCryptographique;
import ca.vinaitsolution.vinasign.signature.application.port.CleDeSignature;
import ca.vinaitsolution.vinasign.signature.domain.AlgorithmeSignature;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.List;

/**
 * Clé de cachet dans un module cryptographique matériel, par PKCS#11 (VS-152, VS-ADR-010) : HSM de Vina en
 * exploitation, SoftHSM2 sur un poste et en CI. La bibliothèque et l'emplacement viennent du fichier de configuration
 * SunPKCS11 ; la clé est désignée par son étiquette.
 *
 * <p>La clé est refusée au démarrage si le module la déclare extractible ou non sensible : une clé de cachet qui peut
 * sortir du module n'en est pas une. Le JDK n'expose ces attributs (CKA_SENSITIVE, CKA_EXTRACTABLE) que dans la
 * description de sa clé PKCS#11 ; le test de contrat fige ce comportement, une évolution du JDK le ferait échouer.
 *
 * <p>Le fournisseur n'est pas inscrit dans la liste globale de la JVM : il est propre à cette clé.
 *
 * <p>PKCS#11 rattache la connexion (C_Login) à l'application, non à la session : le PIN n'est vérifié qu'au premier
 * accès du processus au jeton. Un seul cachet par processus et par jeton en exploitation.
 */
public class ClePkcs11 implements CleDeSignature {

    private final Provider module;
    private final PrivateKey cle;
    private final List<X509Certificate> chaine;
    private final AlgorithmeSignature algorithme;

    public ClePkcs11(Path configuration, char[] pin, String etiquette, List<X509Certificate> chaine) {
        if (chaine == null || chaine.isEmpty()) {
            throw new IllegalStateException("Chaîne de certificats du cachet absente.");
        }
        try {
            this.module = Security.getProvider("SunPKCS11").configure(configuration.toString());
            KeyStore jeton = KeyStore.getInstance("PKCS11", module);
            jeton.load(null, pin);
            if (!(jeton.getKey(etiquette, null) instanceof PrivateKey trouvee)) {
                throw new IllegalStateException("Aucune clé privée d'étiquette « " + etiquette + " » dans le module.");
            }
            this.cle = exigerNonExtractible(trouvee);
        } catch (GeneralSecurityException | java.io.IOException | java.security.InvalidParameterException e) {
            throw new IllegalStateException("Module PKCS#11 du cachet inaccessible.", e);
        } finally {
            if (pin != null) {
                Arrays.fill(pin, '\0');
            }
        }
        this.chaine = List.copyOf(chaine);
        this.algorithme = "EC".equals(cle.getAlgorithm()) ? AlgorithmeSignature.ECDSA_SHA256 : AlgorithmeSignature.RSA_SHA256;
        exigerConcordance();
    }

    static PrivateKey exigerNonExtractible(PrivateKey cle) {
        // Le JDK décrit « sensitive » ou « not sensitive », « extractable » ou « unextractable » : chercher « sensitive »
        // seul accepterait une clé non sensible.
        String attributs = cle.toString();
        if (cle.getEncoded() != null || attributs.contains("not sensitive") || !attributs.contains("unextractable")) {
            throw new IllegalStateException("Clé du cachet extractible ou non sensible : refusée.");
        }
        return cle;
    }

    /** Le certificat de tête doit porter la clé publique de la clé privée désignée : vérifié par une signature d'essai. */
    private void exigerConcordance() {
        byte[] essai = new byte[32];
        Arrays.fill(essai, (byte) 0x5a);
        boolean concorde = OperationCryptographique.executer("Concordance de la clé et du certificat", () -> {
            Signature verification = Signature.getInstance(algorithme == AlgorithmeSignature.ECDSA_SHA256 ? "NONEwithECDSA" : "NONEwithRSA");
            verification.initVerify(chaine.get(0).getPublicKey());
            verification.update(entree(essai));
            return verification.verify(signerEmpreinte(essai));
        });
        if (!concorde) {
            throw new IllegalStateException("Le certificat du cachet ne correspond pas à la clé du module.");
        }
    }

    @Override
    public byte[] signerEmpreinte(byte[] sha256) {
        Empreintes.exigerSha256(sha256);
        return OperationCryptographique.executer("Signature par le module PKCS#11", () -> {
            Signature s = Signature.getInstance(algorithme == AlgorithmeSignature.ECDSA_SHA256 ? "NONEwithECDSA" : "NONEwithRSA", module);
            s.initSign(cle);
            s.update(entree(sha256));
            return s.sign();
        });
    }

    private byte[] entree(byte[] sha256) {
        return algorithme == AlgorithmeSignature.ECDSA_SHA256 ? sha256 : ClePkcs12.digestInfo(sha256);
    }

    @Override
    public AlgorithmeSignature algorithme() {
        return algorithme;
    }

    @Override
    public List<X509Certificate> chaine() {
        return chaine;
    }

    /** Sans la clé ni le PIN : rien de sensible dans une trace. */
    @Override
    public String toString() {
        return "ClePkcs11[" + chaine.get(0).getSubjectX500Principal().getName() + "]";
    }
}
