package ca.vinaitsolution.vinasign.chiffrement.application;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Format d'un objet chiffré (VS-133) : marque {@code VSC1}, version de la clé de données (4 octets), nonce (12 octets),
 * puis le chiffré AES-256-GCM et son étiquette. La clé de l'objet est la donnée associée : un objet recopié sous une
 * autre clé ne se déchiffre pas. Un objet sans la marque a été écrit en clair, avant que l'organisation n'ait de clé.
 * Rangé dans l'application, pas dans le domaine : il s'appuie sur le fournisseur cryptographique de la JVM ({@code javax.crypto}).
 */
public final class ObjetChiffre {

    static final byte[] MARQUE = {'V', 'S', 'C', '1'};
    public static final int NONCE = 12;
    private static final int ENTETE = MARQUE.length + Integer.BYTES + NONCE;
    private static final int ETIQUETTE_BITS = 128;

    private ObjetChiffre() {
    }

    public static boolean estChiffre(byte[] contenu) {
        return contenu.length >= ENTETE && Arrays.equals(contenu, 0, MARQUE.length, MARQUE, 0, MARQUE.length);
    }

    /** Version de la clé de données sous laquelle l'objet a été chiffré. */
    public static int version(byte[] contenu) {
        return ByteBuffer.wrap(contenu, MARQUE.length, Integer.BYTES).getInt();
    }

    public static byte[] chiffrer(byte[] cleDeDonnees, int version, byte[] nonce, String cle, byte[] clair) {
        if (nonce.length != NONCE) {
            throw new IllegalArgumentException("Nonce de " + NONCE + " octets attendu.");
        }
        byte[] chiffre = executer(Cipher.ENCRYPT_MODE, cleDeDonnees, nonce, cle, clair);
        return ByteBuffer.allocate(ENTETE + chiffre.length).put(MARQUE).putInt(version).put(nonce).put(chiffre).array();
    }

    /** {@link ObjetAltere} si le chiffré, son en-tête ou sa clé ne correspondent pas. */
    public static byte[] dechiffrer(byte[] cleDeDonnees, String cle, byte[] contenu) {
        byte[] nonce = Arrays.copyOfRange(contenu, MARQUE.length + Integer.BYTES, ENTETE);
        return executer(Cipher.DECRYPT_MODE, cleDeDonnees, nonce, cle, Arrays.copyOfRange(contenu, ENTETE, contenu.length));
    }

    private static byte[] executer(int mode, byte[] cleDeDonnees, byte[] nonce, String cle, byte[] donnees) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(mode, new SecretKeySpec(cleDeDonnees, "AES"), new GCMParameterSpec(ETIQUETTE_BITS, nonce));
            c.updateAAD(cle.getBytes(StandardCharsets.UTF_8));
            return c.doFinal(donnees);
        } catch (AEADBadTagException e) {
            throw new ObjetAltere();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement AES-GCM indisponible.", e);
        }
    }

    /** L'objet ne se déchiffre pas : altéré, recopié sous une autre clé, ou chiffré sous une autre clé de données. */
    public static final class ObjetAltere extends IllegalStateException {
        ObjetAltere() {
            super("Objet chiffré altéré ou déplacé : il ne se déchiffre pas.");
        }
    }
}
