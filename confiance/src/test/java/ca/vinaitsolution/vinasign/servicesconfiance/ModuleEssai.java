package ca.vinaitsolution.vinasign.servicesconfiance;

import java.security.NoSuchAlgorithmException;
import java.security.Provider;

/** Module d'essai : signe comme un module sain, puis tombe en panne à la demande (HSM perdu après le démarrage). */
public final class ModuleEssai extends Provider {

    private volatile boolean enPanne;

    public ModuleEssai() {
        super("ModuleEssai", "1", "module PKCS#11 simulé");
        putService(new Service(this, "Signature", "NONEwithECDSA",
                "org.bouncycastle.jcajce.provider.asymmetric.ec.SignatureSpi$ecDSAnone", null, null) {
            @Override
            public Object newInstance(Object parametre) throws NoSuchAlgorithmException {
                if (enPanne) {
                    throw new NoSuchAlgorithmException("module hors service");
                }
                return super.newInstance(parametre);
            }
        });
    }

    public void tomberEnPanne() {
        enPanne = true;
    }
}
