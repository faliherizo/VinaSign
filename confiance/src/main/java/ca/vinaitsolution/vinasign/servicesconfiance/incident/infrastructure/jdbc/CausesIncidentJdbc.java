package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.CausesIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.CauseIncident;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Causes actives du référentiel {@code cause_incident_confiance}, lues à chaque ouverture. */
public class CausesIncidentJdbc implements CausesIncident {

    private final JdbcClient jdbc;

    public CausesIncidentJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CauseIncident> active(String code) {
        return jdbc.sql("select code, concerne_cle, procedure from cause_incident_confiance where code = :code and actif")
                .param("code", code)
                .query((r, ligne) -> new CauseIncident(r.getString("code"), r.getBoolean("concerne_cle"), Optional.ofNullable(r.getString("procedure"))))
                .optional();
    }
}
