package ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.confiance.application.port.HistoriqueListe;
import ca.vinaitsolution.vinasign.confiance.domain.AncreDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.EmpreinteAncre;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee.ListeModifieeEntreTemps;
import ca.vinaitsolution.vinasign.confiance.domain.OperationListe;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Liste de confiance dans PostgreSQL : donnée de la plateforme, hors RLS, tables en ajout seulement (changeset 039). */
@Component
class HistoriqueListeJdbc implements HistoriqueListe {

    private final NamedParameterJdbcTemplate jdbc;

    HistoriqueListeJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ModificationListe> toutes() {
        return jdbc.query("""
                SELECT m.version, m.operation, m.motif, m.acteur, m.le, a.empreinte, a.sujet, a.fin, a.certificat
                FROM liste_confiance_modification m JOIN ancre_confiance a ON a.empreinte = m.empreinte ORDER BY m.version""",
                HistoriqueListeJdbc::modification);
    }

    @Override
    public void consigner(ModificationListe m) {
        AncreDeConfiance ancre = m.ancre();
        jdbc.update("""
                INSERT INTO ancre_confiance (empreinte, sujet, fin, certificat) VALUES (:empreinte, :sujet, :fin, :certificat)
                ON CONFLICT (empreinte) DO NOTHING""", new MapSqlParameterSource("empreinte", ancre.empreinte().hex())
                .addValue("sujet", ancre.sujet()).addValue("fin", Timestamp.from(ancre.fin())).addValue("certificat", ancre.certificat()));
        try {
            jdbc.update("""
                    INSERT INTO liste_confiance_modification (version, operation, empreinte, motif, acteur, le)
                    VALUES (:version, :operation, :empreinte, :motif, :acteur, :le)""", new MapSqlParameterSource("version", m.version())
                    .addValue("operation", m.operation().code()).addValue("empreinte", ancre.empreinte().hex())
                    .addValue("motif", m.motif()).addValue("acteur", m.acteur().reference()).addValue("le", Timestamp.from(m.le())));
        } catch (DuplicateKeyException devancee) {
            throw new ListeModifieeEntreTemps(m.version());
        }
    }

    private static ModificationListe modification(ResultSet r, int ligne) throws SQLException {
        AncreDeConfiance ancre = new AncreDeConfiance(new EmpreinteAncre(r.getString("empreinte")), r.getString("sujet"),
                r.getTimestamp("fin").toInstant(), r.getBytes("certificat"));
        return new ModificationListe(r.getLong("version"), OperationListe.deCode(r.getString("operation")), ancre,
                r.getString("motif"), new Acteur(r.getString("acteur")), r.getTimestamp("le").toInstant());
    }
}
