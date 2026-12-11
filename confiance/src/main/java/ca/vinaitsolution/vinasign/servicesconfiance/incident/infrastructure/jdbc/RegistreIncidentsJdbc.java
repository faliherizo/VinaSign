package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.RegistreIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.CauseIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Declarant;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.DescriptionIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Perimetre;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.ProcedureCompromission;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Incidents en table {@code confiance.incident_confiance}. La cause, sa portée (clé ou non) et la procédure indiquée y
 * sont figées à l'ouverture : un référentiel modifié ensuite ne réécrit pas ce qui a été dit à la personne.
 */
public class RegistreIncidentsJdbc implements RegistreIncidents {

    private final JdbcClient jdbc;

    public RegistreIncidentsJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void ajouter(Incident i) {
        Optional<ProcedureCompromission> p = i.procedure();
        jdbc.sql("insert into incident_confiance (id, cause, concerne_cle, site, autorite, description, declarant, ouvert_le, "
                        + "procedure_section, procedure_adresse) values (:id, :cause, :cle, :site, :autorite, :description, :declarant, :le, "
                        + ":section, :adresse)")
                .param("id", i.id()).param("cause", i.cause().code()).param("cle", i.cause().concerneUneCle())
                .param("site", i.perimetre().site().orElse(null)).param("autorite", i.perimetre().autorite().orElse(null))
                .param("description", i.description().texte()).param("declarant", i.ouverture().par().identifiant())
                .param("le", OffsetDateTime.ofInstant(i.ouverture().le(), ZoneOffset.UTC))
                .param("section", p.flatMap(ProcedureCompromission::section).orElse(null))
                .param("adresse", p.flatMap(ProcedureCompromission::adresse).orElse(null))
                .update();
    }

    @Override
    public List<Incident> ouverts(int limite) {
        return jdbc.sql("select * from incident_confiance where clos_le is null order by ouvert_le desc, id limit :limite")
                .param("limite", limite).query((r, ligne) -> incident(r)).list();
    }

    private static Incident incident(ResultSet r) throws SQLException {
        boolean cle = r.getBoolean("concerne_cle");
        Optional<String> section = Optional.ofNullable(r.getString("procedure_section"));
        Optional<ProcedureCompromission> procedure = cle
                ? Optional.of(new ProcedureCompromission(section, Optional.ofNullable(r.getString("procedure_adresse")))) : Optional.empty();
        return new Incident(r.getObject("id", UUID.class), new CauseIncident(r.getString("cause"), cle, section),
                new Perimetre(Optional.ofNullable(r.getString("site")), Optional.ofNullable(r.getString("autorite"))),
                new DescriptionIncident(r.getString("description")),
                new Incident.Ouverture(new Declarant(r.getString("declarant")), r.getObject("ouvert_le", OffsetDateTime.class).toInstant()),
                procedure);
    }
}
