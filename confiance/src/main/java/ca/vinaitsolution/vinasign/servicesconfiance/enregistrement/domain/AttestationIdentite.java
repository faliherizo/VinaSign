package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Résultat d'une vérification d'identité attesté par la plateforme (VS-131) : fournisseur, méthode et niveau d'assurance
 * (codes de référentiel), référence opaque de la vérification chez le fournisseur, et instant de la vérification. Aucun
 * de ces champs ne nomme la personne : ils entrent tels quels au journal de confiance (VS-ADR-012).
 */
public record AttestationIdentite(String fournisseur, String methode, String assurance, String reference, Instant verifieeLe) {

    private static final Pattern CODE = Pattern.compile("[a-z0-9][a-z0-9-]{0,63}");
    private static final Pattern REFERENCE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}");

    public AttestationIdentite {
        code(fournisseur, "fournisseur");
        code(methode, "méthode");
        code(assurance, "niveau d'assurance");
        if (reference == null || !REFERENCE.matcher(reference).matches()) {
            throw new IllegalArgumentException("Attestation d'identité : référence opaque de la vérification attendue.");
        }
        Objects.requireNonNull(verifieeLe, "instant de la vérification");
    }

    private static void code(String valeur, String nom) {
        if (valeur == null || !CODE.matcher(valeur).matches()) {
            throw new IllegalArgumentException("Attestation d'identité : code attendu pour « " + nom + " ».");
        }
    }
}
