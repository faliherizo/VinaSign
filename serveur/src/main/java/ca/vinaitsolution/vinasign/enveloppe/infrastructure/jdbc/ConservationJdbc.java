package ca.vinaitsolution.vinasign.enveloppe.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.enveloppe.application.port.ConservationEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.domain.EvenementEnveloppe;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Conservation (VS-112) par les fonctions de plateforme de la base : la tâche n'agit au nom d'aucune organisation. */
@Component
class ConservationJdbc implements ConservationEnveloppes {

    private final NamedParameterJdbcTemplate jdbc;

    ConservationJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<EnveloppeEchue> echues(Instant maintenant, int limite) {
        return jdbc.query("SELECT id, tenant_id FROM enveloppes_a_pseudonymiser(:maintenant, :limite)", lot(maintenant, limite),
                (rs, n) -> new EnveloppeEchue(rs.getObject("id", UUID.class), rs.getObject("tenant_id", UUID.class)));
    }

    @Override
    public boolean pseudonymiser(EvenementEnveloppe ev) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT enveloppe_pseudonymiser(:id, :le, :evenement, :type, :acteur)",
                new MapSqlParameterSource().addValue("id", ev.enveloppe().valeur()).addValue("le", Timestamp.from(ev.survenuLe()))
                        .addValue("evenement", ev.id()).addValue("type", ev.type()).addValue("acteur", ev.acteur()), Boolean.class));
    }

    @Override
    public List<String> objetsDus(Instant maintenant, int limite) {
        return jdbc.queryForList("SELECT cle_objet FROM objets_a_supprimer(:maintenant, :limite)", lot(maintenant, limite), String.class);
    }

    @Override
    public void objetSupprime(String cle) {
        jdbc.queryForList("SELECT objet_supprime(:cle)", new MapSqlParameterSource("cle", cle));
    }

    @Override
    public void reporter(String cle, Instant prochainEssai) {
        jdbc.queryForList("SELECT objet_reporter(:cle, :prochain)", new MapSqlParameterSource("cle", cle)
                .addValue("prochain", Timestamp.from(prochainEssai)));
    }

    private static MapSqlParameterSource lot(Instant maintenant, int limite) {
        return new MapSqlParameterSource("maintenant", Timestamp.from(maintenant)).addValue("limite", limite);
    }
}
