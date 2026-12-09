package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;
import ca.vinaitsolution.vinasign.confiance.domain.CatalogueFournisseurs;
import ca.vinaitsolution.vinasign.confiance.domain.ChoixFournisseurRefuse;
import ca.vinaitsolution.vinasign.confiance.domain.FournisseurConfiance;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** VS-157 — fournisseur effectif et fournisseur choisissable, décidés par le seul catalogue du référentiel. */
class FournisseurConfianceDomaineTest {

    private static final FournisseurConfiance TRUST = new FournisseurConfiance("vinasign-trust", "vinasign-trust", true, Set.of());
    private static final FournisseurConfiance FEDERAL = new FournisseurConfiance("trust-federal", "federal", true, Set.of("ca"));
    private static final FournisseurConfiance TIERS_QC = new FournisseurConfiance("tiers-qc", "tiers", false, Set.of("ca-qc"));
    private static final CatalogueFournisseurs CATALOGUE = new CatalogueFournisseurs(List.of(FEDERAL, TRUST, TIERS_QC));

    @Test
    void un_fournisseur_sans_juridiction_les_couvre_toutes_et_ses_juridictions_sont_figees() {
        assertThat(TRUST.couvre("ca-qc")).isTrue();
        assertThat(TIERS_QC.couvre("ca-qc")).isTrue();
        assertThat(TIERS_QC.couvre("ca")).isFalse();
        Set<String> juridictions = new HashSet<>(Set.of("ca"));
        FournisseurConfiance f = new FournisseurConfiance("f", "a", false, juridictions);
        juridictions.add("ca-qc");
        assertThat(f.couvre("ca-qc")).isFalse();
        assertThatThrownBy(() -> new FournisseurConfiance(null, "a", false, Set.of())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FournisseurConfiance("f", null, false, Set.of())).isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_choix_applicable_l_emporte_sinon_le_premier_defaut_qui_couvre_la_juridiction() {
        assertThat(CATALOGUE.effectif("ca-qc", Optional.of("tiers-qc"))).isEqualTo(TIERS_QC);
        assertThat(CATALOGUE.effectif("ca-qc", Optional.empty())).as("défaut ne couvrant pas ca-qc écarté").isEqualTo(TRUST);
        assertThat(CATALOGUE.effectif("ca", Optional.empty())).as("premier défaut dans l'ordre").isEqualTo(FEDERAL);
        assertThat(CATALOGUE.effectif("ca", Optional.of("tiers-qc"))).as("choix hors juridiction").isEqualTo(FEDERAL);
        assertThat(CATALOGUE.effectif("ca-qc", Optional.of("retire"))).as("choix retiré du référentiel").isEqualTo(TRUST);
    }

    @Test
    void sans_defaut_pour_la_juridiction_le_referentiel_mal_tenu_est_signale() {
        assertThatThrownBy(() -> new CatalogueFournisseurs(List.of(TIERS_QC)).effectif("ca", Optional.empty()))
                .isInstanceOf(ChoixFournisseurRefuse.AucunParDefaut.class).hasMessageContaining("« ca »")
                .extracting(e -> ((ErreurMetier) e).nature()).isEqualTo(ErreurMetier.Nature.INTROUVABLE);
    }

    @Test
    void un_fournisseur_se_choisit_actif_couvrant_la_juridiction_et_configure() {
        assertThat(CATALOGUE.choisissable("tiers-qc", "ca-qc", Set.of("tiers"))).isEqualTo(TIERS_QC);
        assertThatThrownBy(() -> CATALOGUE.choisissable("inconnu", "ca-qc", Set.of("tiers")))
                .isInstanceOf(ChoixFournisseurRefuse.Inconnu.class).hasMessageContaining("« inconnu »");
        assertThatThrownBy(() -> CATALOGUE.choisissable("tiers-qc", "ca", Set.of("tiers")))
                .isInstanceOf(ChoixFournisseurRefuse.HorsJuridiction.class).hasMessageContaining("« tiers-qc »").hasMessageContaining("« ca »");
        assertThatThrownBy(() -> CATALOGUE.choisissable("tiers-qc", "ca-qc", Set.of("vinasign-trust")))
                .isInstanceOf(ChoixFournisseurRefuse.NonConfigure.class).hasMessageContaining("« tiers-qc »")
                .extracting(e -> ((ErreurMetier) e).type()).isEqualTo("fournisseur-non-configure");
    }

    @Test
    void le_catalogue_est_fige() {
        List<FournisseurConfiance> actifs = new java.util.ArrayList<>(List.of(TRUST));
        CatalogueFournisseurs catalogue = new CatalogueFournisseurs(actifs);
        actifs.clear();
        assertThat(catalogue.actifs()).containsExactly(TRUST);
    }
}
