package ca.vinaitsolution.vinasign.confiance.infrastructure.pkcs11;

import ca.vinaitsolution.vinasign.confiance.application.port.ModuleCertificatsIndividuels;
import java.nio.file.Path;
import java.security.PrivateKey;
import java.time.Clock;

/**
 * Clés éphémères des certificats individuels (VS-173) dans le module de la plateforme, par PKCS#11. La génération et
 * l'installation suivent les clés de cachet (clé non extractible, certificat provisoire puis délivré) ; la clé signe
 * dans le module puis est détruite.
 */
public class ModuleCertificatsIndividuelsPkcs11 extends ModuleCachetsPkcs11 implements ModuleCertificatsIndividuels {

    public ModuleCertificatsIndividuelsPkcs11(Path configuration, char[] pin, Clock horloge) {
        super(configuration, pin, horloge);
    }

    @Override
    public synchronized byte[] signer(String etiquette, byte[] donnees) {
        return operer("Signature refusée par le module.", () -> {
            if (!(jeton().getKey(etiquette, null) instanceof PrivateKey cle)) {
                throw new IllegalStateException("Aucune clé d'étiquette « " + etiquette + " » dans le module.");
            }
            SignataireEcDuModule signataire = new SignataireEcDuModule(fournisseur(), cle);
            signataire.getOutputStream().write(donnees);
            return signataire.getSignature();
        });
    }

    @Override
    public synchronized void detruire(String etiquette) {
        operer("Destruction de la clé refusée par le module.", () -> {
            if (jeton().containsAlias(etiquette)) {
                jeton().deleteEntry(etiquette);
            }
            return null;
        });
    }
}
