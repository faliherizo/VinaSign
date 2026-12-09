package ca.vinaitsolution.vinasign.confiance.domain;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Fournisseurs de confiance actifs, dans l'ordre du référentiel. Le fournisseur effectif d'une organisation pour une
 * juridiction est celui qu'elle a choisi tant qu'il reste actif et la couvre ; sinon le premier fournisseur par défaut
 * qui la couvre. Un choix devenu inapplicable ne bloque donc jamais la signature : il retombe sur le défaut.
 */
public record CatalogueFournisseurs(List<FournisseurConfiance> actifs) {

    public CatalogueFournisseurs {
        actifs = List.copyOf(actifs);
    }

    public FournisseurConfiance effectif(String juridiction, Optional<String> choix) {
        return choix.flatMap(code -> applicable(code, juridiction)).or(() -> parDefaut(juridiction))
                .orElseThrow(() -> new ChoixFournisseurRefuse.AucunParDefaut(juridiction));
    }

    /** Fournisseur qu'une organisation peut choisir : actif, couvrant la juridiction, et dont l'adaptateur est configuré. */
    public FournisseurConfiance choisissable(String code, String juridiction, Set<String> adaptateursDisponibles) {
        FournisseurConfiance fournisseur = actifs.stream().filter(f -> f.code().equals(code)).findFirst()
                .orElseThrow(() -> new ChoixFournisseurRefuse.Inconnu(code));
        if (!fournisseur.couvre(juridiction)) {
            throw new ChoixFournisseurRefuse.HorsJuridiction(code, juridiction);
        }
        if (!adaptateursDisponibles.contains(fournisseur.adaptateur())) {
            throw new ChoixFournisseurRefuse.NonConfigure(code);
        }
        return fournisseur;
    }

    private Optional<FournisseurConfiance> applicable(String code, String juridiction) {
        return actifs.stream().filter(f -> f.code().equals(code) && f.couvre(juridiction)).findFirst();
    }

    private Optional<FournisseurConfiance> parDefaut(String juridiction) {
        return actifs.stream().filter(f -> f.parDefaut() && f.couvre(juridiction)).findFirst();
    }
}
