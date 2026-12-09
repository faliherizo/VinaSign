package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

/** Lit une demande PKCS#10 et vérifie qu'elle est signée par la clé qu'elle porte (preuve de possession). */
public interface PreuveDePossession {

    /** @return la clé publique du sujet (SubjectPublicKeyInfo DER) */
    byte[] clePublique(byte[] demandePkcs10);

    final class DemandeIllisible extends IllegalArgumentException {
        public DemandeIllisible() {
            super("Demande PKCS#10 illisible ou non signée par sa clé.");
        }
    }
}
