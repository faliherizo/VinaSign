package ca.vinaitsolution.vinasign.notification.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.notification.application.port.ConservationBoitesEnvoi;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Purge par la fonction de plateforme {@code boites_envoi_purger} : la tâche n'agit au nom d'aucune organisation. */
@Component
class ConservationBoitesEnvoiJdbc implements ConservationBoitesEnvoi {

    private final NamedParameterJdbcTemplate jdbc;

    ConservationBoitesEnvoiJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int purger(Instant maintenant) {
        Integer n = jdbc.queryForObject("SELECT boites_envoi_purger(:maintenant)",
                new MapSqlParameterSource("maintenant", Timestamp.from(maintenant)), Integer.class);
        return n == null ? 0 : n;
    }
}
