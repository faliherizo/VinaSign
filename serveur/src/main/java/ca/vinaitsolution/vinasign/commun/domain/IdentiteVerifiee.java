package ca.vinaitsolution.vinasign.commun.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Vérification d'identité réussie d'un signataire, telle qu'un autre contexte peut la lire (VS-131, VS-130) : codes du
 * fournisseur, de la méthode et du niveau d'assurance, référence opaque, instant de la conclusion. Aucun champ ne nomme
 * la personne.
 */
public record IdentiteVerifiee(String fournisseur, String methode, String assurance, String reference, Instant verifieeLe) {

    public IdentiteVerifiee {
        Objects.requireNonNull(fournisseur, "fournisseur");
        Objects.requireNonNull(methode, "méthode");
        Objects.requireNonNull(assurance, "niveau d'assurance");
        Objects.requireNonNull(reference, "référence");
        Objects.requireNonNull(verifieeLe, "instant de la vérification");
    }
}
