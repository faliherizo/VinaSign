package ca.vinaitsolution.vinasign.chiffrement.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.chiffrement.application.port.ClesDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationInaccessible;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Clés de données enveloppées (VS-133), sous la RLS de l'organisation. */
@Repository
class ClesDeDonneesJdbc implements ClesDeDonnees {

    private final NamedParameterJdbcTemplate jdbc;

    ClesDeDonneesJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CleDeDonnees> active(IdentifiantOrganisation o) {
        return jdbc.query("SELECT * FROM cle_donnees_organisation WHERE tenant_id = :o ORDER BY version DESC LIMIT 1",
                new MapSqlParameterSource("o", o.valeur()), (rs, n) -> lire(rs)).stream().findFirst();
    }

    @Override
    public Optional<CleDeDonnees> version(IdentifiantOrganisation o, int version) {
        return jdbc.query("SELECT * FROM cle_donnees_organisation WHERE tenant_id = :o AND version = :v",
                new MapSqlParameterSource("o", o.valeur()).addValue("v", version), (rs, n) -> lire(rs)).stream().findFirst();
    }

    @Override
    public List<CleDeDonnees> toutes(IdentifiantOrganisation o) {
        return jdbc.query("SELECT * FROM cle_donnees_organisation WHERE tenant_id = :o ORDER BY version", new MapSqlParameterSource("o", o.valeur()),
                (rs, n) -> lire(rs));
    }

    @Override
    public void ajouter(CleDeDonnees c) {
        try {
            jdbc.update("""
                    INSERT INTO cle_donnees_organisation (tenant_id, version, coffre, uri_cle, cle_enveloppee, creee_le)
                    VALUES (:o, :v, :coffre, :uri, :enveloppee, :creee)""", parametres(c).addValue("creee", Timestamp.from(c.creeeLe())));
        } catch (DuplicateKeyException concurrente) {
            throw new CleOrganisationInaccessible("Une autre configuration de la clé vient d'être retenue : recommencer.");
        }
    }

    @Override
    public void reenvelopper(CleDeDonnees c) {
        jdbc.update("UPDATE cle_donnees_organisation SET coffre = :coffre, uri_cle = :uri, cle_enveloppee = :enveloppee WHERE tenant_id = :o AND version = :v",
                parametres(c));
    }

    private static MapSqlParameterSource parametres(CleDeDonnees c) {
        return new MapSqlParameterSource("o", c.organisation().valeur()).addValue("v", c.version()).addValue("coffre", c.coffre())
                .addValue("uri", c.uriCle()).addValue("enveloppee", c.enveloppee());
    }

    private static CleDeDonnees lire(ResultSet rs) throws SQLException {
        return new CleDeDonnees(new IdentifiantOrganisation(rs.getObject("tenant_id", UUID.class)), rs.getInt("version"), rs.getString("coffre"),
                rs.getString("uri_cle"), rs.getBytes("cle_enveloppee"), rs.getTimestamp("creee_le").toInstant());
    }
}
