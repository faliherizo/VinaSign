package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.domain.ValeurReferentiel;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ConsulterReferentielTest {

    private static final ValeurReferentiel SAIN = new ValeurReferentiel("sain", new ValeurReferentiel.Libelles("Sain", "Healthy"),
            Map.of("tonalite", "succes"));

    private final ConsulterReferentiel consulter = new ConsulterReferentiel(
            type -> "etat-service-confiance".equals(type) ? Optional.of(List.of(SAIN)) : Optional.empty());

    @Test
    void un_type_connu_rend_ses_valeurs_actives() {
        assertThat(consulter.valeurs("etat-service-confiance")).containsExactly(SAIN);
    }

    @Test
    void un_type_inconnu_est_introuvable_sans_recopier_le_type() {
        assertThatThrownBy(() -> consulter.valeurs("<script>")).isInstanceOf(ReferentielInconnu.class)
                .hasMessage("Référentiel inconnu.");
    }
}
