package ca.vinaitsolution.vinasign.confiance.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Vérification d'identité d'un signataire telle que la plateforme l'atteste aux services de confiance (VS-131, VS-173) :
 * codes du fournisseur, de la méthode et du niveau d'assurance, référence opaque chez le fournisseur, instant. Aucun de
 * ces champs ne nomme la personne.
 */
public record AttestationIdentite(String fournisseur, String methode, String assurance, String reference, Instant verifieeLe) {

    public AttestationIdentite {
        Objects.requireNonNull(fournisseur, "fournisseur");
        Objects.requireNonNull(methode, "méthode");
        Objects.requireNonNull(assurance, "niveau d'assurance");
        Objects.requireNonNull(reference, "référence de la vérification");
        Objects.requireNonNull(verifieeLe, "instant de la vérification");
    }
}
