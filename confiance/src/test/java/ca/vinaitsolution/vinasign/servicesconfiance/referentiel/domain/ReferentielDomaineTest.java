package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Une valeur de référentiel : libellés dans les deux langues, attributs scalaires seulement, figés une fois lus. */
class ReferentielDomaineTest {

    private static final ValeurReferentiel.Libelles LIBELLES = new ValeurReferentiel.Libelles("Émet des jetons", "Issuing tokens");

    @Test
    void les_attributs_scalaires_sont_gardes_dans_leur_ordre_et_figes() {
        Map<String, Object> attributs = new java.util.LinkedHashMap<>();
        attributs.put("codeCrl", 1);
        attributs.put("exigeDateCompromission", true);
        attributs.put("tonalite", "succes");
        ValeurReferentiel valeur = new ValeurReferentiel("emet", LIBELLES, attributs);
        attributs.put("ajout", "après");
        assertThat(valeur.attributs()).containsExactly(Map.entry("codeCrl", 1), Map.entry("exigeDateCompromission", true),
                Map.entry("tonalite", "succes"));
        assertThatThrownBy(() -> valeur.attributs().put("x", "y")).isInstanceOf(UnsupportedOperationException.class);
        assertThat(valeur.libelles().en()).isEqualTo("Issuing tokens");
    }

    @Test
    void un_attribut_non_scalaire_ou_nul_est_refuse() {
        assertThatThrownBy(() -> new ValeurReferentiel("emet", LIBELLES, Map.of("liste", List.of(1))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("« liste »");
        Map<String, Object> nul = new HashMap<>();
        nul.put("vide", null);
        assertThatThrownBy(() -> new ValeurReferentiel("emet", LIBELLES, nul)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void code_libelles_et_attributs_sont_exiges() {
        assertThatThrownBy(() -> new ValeurReferentiel(null, LIBELLES, Map.of())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ValeurReferentiel("emet", null, Map.of())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ValeurReferentiel("emet", LIBELLES, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ValeurReferentiel.Libelles(null, "en")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ValeurReferentiel.Libelles("fr", null)).isInstanceOf(NullPointerException.class);
    }
}
