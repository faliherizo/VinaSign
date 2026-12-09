package ca.vinaitsolution.vinasign.signature.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-157 — le registre rend le cachet de l'adaptateur du fournisseur de l'organisation, et refuse franchement un adaptateur absent. */
class CachetsParFournisseurTest {

    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.fromString("5a0f3c2e-1d4b-4f6a-9b8c-7e6d5c4b3a21"));

    @Test
    void chaque_organisation_recoit_le_cachet_de_son_adaptateur() {
        Cachet plateforme = new CachetIndisponible();
        Cachet tiers = new CachetIndisponible();
        Map<String, String> adaptateurDe = new HashMap<>(Map.of(ORG.valeur().toString(), "tiers"));
        Map<String, Cachet> adaptateurs = new HashMap<>(Map.of("plateforme", plateforme, "tiers", tiers));
        CachetsParFournisseur registre = new CachetsParFournisseur(adaptateurs, o -> adaptateurDe.getOrDefault(o.valeur().toString(), "plateforme"));
        adaptateurs.clear();

        assertThat(registre.de(ORG)).isSameAs(tiers);
        assertThat(registre.de(new IdentifiantOrganisation(UUID.fromString("9c8b7a6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d")))).isSameAs(plateforme);
        assertThat(registre.disponibles()).containsExactlyInAnyOrder("plateforme", "tiers");

        adaptateurDe.put(ORG.valeur().toString(), "retire");
        assertThatThrownBy(() -> registre.de(ORG)).isInstanceOf(IllegalStateException.class).hasMessageContaining("« retire »");
    }
}
