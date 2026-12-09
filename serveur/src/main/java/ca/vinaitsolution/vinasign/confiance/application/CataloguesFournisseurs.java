package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.confiance.domain.CatalogueFournisseurs;
import ca.vinaitsolution.vinasign.confiance.domain.FournisseurConfiance;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ReferentielInconnu;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lecture du référentiel {@code fournisseur-confiance} (VS-157) : attributs {@code adaptateur}, {@code par-defaut}
 * ({@code "true"}) et {@code juridictions} (codes séparés par des espaces). Une valeur ajoutée en base, commune ou propre
 * à l'organisation courante, est lue à l'appel suivant, sans redéploiement.
 */
final class CataloguesFournisseurs {

    static final CodeReferentiel FOURNISSEURS = new CodeReferentiel("fournisseur-confiance");
    static final CodeReferentiel JURIDICTIONS = new CodeReferentiel("juridiction");

    private CataloguesFournisseurs() {
    }

    static CatalogueFournisseurs lire(Referentiels referentiels) {
        return new CatalogueFournisseurs(valeurs(referentiels, FOURNISSEURS).stream().map(CataloguesFournisseurs::fournisseur).toList());
    }

    static List<String> juridictions(Referentiels referentiels) {
        return valeurs(referentiels, JURIDICTIONS).stream().map(v -> v.code().valeur()).toList();
    }

    private static List<ValeurReferentiel> valeurs(Referentiels referentiels, CodeReferentiel type) {
        return referentiels.type(type).orElseThrow(() -> new ReferentielInconnu(type)).valeursActives();
    }

    private static FournisseurConfiance fournisseur(ValeurReferentiel v) {
        String code = v.code().valeur();
        return new FournisseurConfiance(code, v.attributs().getOrDefault("adaptateur", code),
                Boolean.parseBoolean(v.attributs().get("par-defaut")), codes(v.attributs().getOrDefault("juridictions", "")));
    }

    private static Set<String> codes(String liste) {
        return Arrays.stream(liste.split("\\s+")).filter(c -> !c.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }
}
