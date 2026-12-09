package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.PreuveDePossession;
import java.io.IOException;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.PKCSException;

/** Preuve de possession par la signature de la demande PKCS#10 (RFC 2986), vérifiée avec la clé qu'elle porte. */
public final class PreuveDePossessionPkcs10 implements PreuveDePossession {

    @Override
    public byte[] clePublique(byte[] demandePkcs10) {
        try {
            PKCS10CertificationRequest demande = new PKCS10CertificationRequest(demandePkcs10);
            if (!demande.isSignatureValid(new JcaContentVerifierProviderBuilder().build(demande.getSubjectPublicKeyInfo()))) {
                throw new DemandeIllisible();
            }
            return demande.getSubjectPublicKeyInfo().getEncoded();
        } catch (IOException | OperatorCreationException | PKCSException | RuntimeException illisible) {
            throw new DemandeIllisible();
        }
    }
}
