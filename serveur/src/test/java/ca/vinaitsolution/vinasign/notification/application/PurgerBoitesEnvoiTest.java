package ca.vinaitsolution.vinasign.notification.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PurgerBoitesEnvoiTest {

    @Test
    void la_purge_part_de_l_heure_de_l_horloge_et_rend_le_nombre_retire() {
        Instant maintenant = Instant.parse("2027-03-01T08:00:00Z");
        List<Instant> appels = new ArrayList<>();
        PurgerBoitesEnvoi purge = new PurgerBoitesEnvoi(m -> {
            appels.add(m);
            return 7;
        }, Clock.fixed(maintenant, ZoneOffset.UTC));

        assertThat(purge.executer()).isEqualTo(7);
        assertThat(appels).containsExactly(maintenant);
    }
}
