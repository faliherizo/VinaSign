package ca.vinaitsolution.vinasign.confiance.domain;

import java.util.Objects;
import java.util.Set;

/**
 * Fournisseur de confiance (VS-157, VS-ADR-011) : une valeur du référentiel {@code fournisseur-confiance}. Son adaptateur
 * désigne l'implémentation configurée qui signe et horodate pour lui ; ses juridictions bornent où il peut être choisi
 * (aucune : partout).
 *
 * @param code        code de la valeur du référentiel
 * @param adaptateur  code de l'adaptateur configuré
 * @param parDefaut   fournisseur retenu pour une organisation qui n'a rien choisi
 * @param juridictions codes du référentiel {@code juridiction} couverts ; vide : toutes
 */
public record FournisseurConfiance(String code, String adaptateur, boolean parDefaut, Set<String> juridictions) {

    public FournisseurConfiance {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(adaptateur, "adaptateur");
        juridictions = Set.copyOf(juridictions);
    }

    public boolean couvre(String juridiction) {
        return juridictions.isEmpty() || juridictions.contains(juridiction);
    }
}
