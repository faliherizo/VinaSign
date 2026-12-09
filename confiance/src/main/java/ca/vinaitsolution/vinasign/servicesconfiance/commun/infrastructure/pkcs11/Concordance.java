package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.cert.X509Certificate;

/**
 * Vérifie au démarrage que la clé du module correspond au certificat publié : une signature d'essai faite dans le module
 * doit se vérifier avec la clé publique du certificat. Sans cela, un mauvais certificat produirait des réponses que
 * personne ne saurait vérifier.
 */
public final class Concordance {

    private Concordance() {
    }

    public static void exiger(ClePkcs11 cle, X509Certificate certificat) throws GeneralSecurityException, IOException {
        byte[] essai = "concordance".getBytes(StandardCharsets.US_ASCII);
        SignataireDuModule signataire = new SignataireDuModule(cle);
        signataire.getOutputStream().write(essai, 0, essai.length);
        byte[] valeur = signataire.getSignature();
        Signature verification = Signature.getInstance(SignataireDuModule.algorithmeJca(cle));
        verification.initVerify(certificat.getPublicKey());
        verification.update(essai);
        if (!verification.verify(valeur)) {
            throw new IllegalStateException("Le certificat ne correspond pas à la clé du module.");
        }
    }
}
