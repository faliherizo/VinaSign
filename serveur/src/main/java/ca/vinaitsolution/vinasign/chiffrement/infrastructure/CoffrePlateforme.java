package ca.vinaitsolution.vinasign.chiffrement.infrastructure;

import ca.vinaitsolution.vinasign.chiffrement.application.port.CoffreDeCles;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationRevoquee;
import java.security.GeneralSecurityException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * Coffre de la plateforme (VS-133) : les clés AES-256 de la plateforme, nommées, viennent de l'environnement ou de Key
 * Vault. L'URI de la clé est son nom. L'enveloppe suit l'AES Key Wrap (RFC 3394). Une clé retirée de la configuration
 * vaut révocation.
 */
public class CoffrePlateforme implements CoffreDeCles {

    public static final String CODE = "plateforme";

    private final Map<String, byte[]> cles;

    /** @param cles nom → clé AES-256 en base64 */
    public CoffrePlateforme(Map<String, String> cles) {
        this.cles = cles.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> {
            byte[] cle = Base64.getDecoder().decode(e.getValue().strip());
            if (cle.length != 32) {
                throw new IllegalStateException("Clé de plateforme « " + e.getKey() + " » : 32 octets (AES-256) attendus.");
            }
            return cle;
        }));
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public void verifierUri(String uriCle) {
        if (!cles.containsKey(uriCle)) {
            throw new IllegalArgumentException("Clé de plateforme inconnue.");
        }
    }

    @Override
    public byte[] envelopper(String uriCle, byte[] cleDeDonnees) {
        return avec(Cipher.WRAP_MODE, uriCle, c -> c.wrap(new SecretKeySpec(cleDeDonnees, "AES")));
    }

    /** Une enveloppe que la clé nommée ne déballe pas (autre clé, ou enveloppe altérée) vaut révocation : aucune donnée n'en sort. */
    @Override
    public byte[] deballer(String uriCle, byte[] enveloppee) {
        return avec(Cipher.UNWRAP_MODE, uriCle, c -> {
            try {
                return ((Key) c.unwrap(enveloppee, "AES", Cipher.SECRET_KEY)).getEncoded();
            } catch (InvalidKeyException e) {
                throw new CleOrganisationRevoquee();
            }
        });
    }

    private interface Operation {
        byte[] sur(Cipher c) throws GeneralSecurityException;
    }

    private byte[] avec(int mode, String uriCle, Operation operation) {
        try {
            Cipher c = Cipher.getInstance("AESWrap");
            c.init(mode, kek(uriCle));
            return operation.sur(c);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Enveloppe AES indisponible.", e);
        }
    }

    private SecretKeySpec kek(String uriCle) {
        byte[] cle = cles.get(uriCle);
        if (cle == null) {
            throw new CleOrganisationRevoquee();
        }
        return new SecretKeySpec(cle, "AES");
    }
}
