package ca.vinaitsolution.vinasign.enveloppe.application.port;

/**
 * Suppression d'un objet du stockage, à l'échéance de sa conservation (VS-112). Séparée de l'écriture et de la lecture :
 * seule la tâche de pseudonymisation efface.
 */
public interface SuppressionDocuments {

    /** Supprime l'objet et toutes ses versions ; sans effet s'il n'existe plus. {@link ObjetVerrouille} s'il est encore sous verrou. */
    void supprimer(String cle);

    /** L'objet est encore sous verrou d'immuabilité (WORM) : la suppression est à retenter après sa levée. */
    final class ObjetVerrouille extends RuntimeException {

        public ObjetVerrouille(String cle, Throwable cause) {
            super("Objet encore sous verrou : " + cle, cause);
        }
    }
}
