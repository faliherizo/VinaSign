package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.domain.ValeurReferentiel;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Référentiels lus dans leur table, une requête fixe par type : le type demandé choisit une requête, il n'entre jamais
 * dans le SQL. Un type de plus s'ajoute par une définition de plus, sans toucher aux autres.
 */
public class ReferentielsJdbc implements Referentiels {

    /** Lecture des attributs propres à un référentiel, depuis la ligne courante. */
    @FunctionalInterface
    interface Attributs {
        Map<String, Object> lire(ResultSet ligne) throws SQLException;
    }

    record Definition(String requete, Attributs attributs) {
    }

    static final Map<String, Definition> DEFINITIONS = Map.of(
            "etat-service-confiance", new Definition(
                    "select code, libelle_fr, libelle_en, tonalite from etat_service_confiance where actif order by ordre, code",
                    r -> Map.of("tonalite", r.getString("tonalite"))),
            "motif-revocation", new Definition(
                    "select code, libelle_fr, libelle_en, code_crl, exige_date_compromission, description_fr, description_en "
                            + "from motif_revocation_certificat where actif order by ordre, code",
                    ReferentielsJdbc::motif),
            "type-operation-confiance", new Definition(
                    "select code, libelle_fr, libelle_en from type_operation_confiance where actif order by ordre, code",
                    r -> Map.of()),
            "cause-incident-confiance", new Definition(
                    "select code, libelle_fr, libelle_en, concerne_cle, procedure, description_fr, description_en "
                            + "from cause_incident_confiance where actif order by ordre, code",
                    ReferentielsJdbc::cause));

    private final JdbcClient jdbc;

    public ReferentielsJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<List<ValeurReferentiel>> actives(String type) {
        return Optional.ofNullable(DEFINITIONS.get(type))
                .map(d -> jdbc.sql(d.requete()).query((r, n) -> valeur(r, d.attributs())).list());
    }

    private static ValeurReferentiel valeur(ResultSet r, Attributs attributs) throws SQLException {
        return new ValeurReferentiel(r.getString("code"),
                new ValeurReferentiel.Libelles(r.getString("libelle_fr"), r.getString("libelle_en")), attributs.lire(r));
    }

    /** Descriptions par langue en attributs : la réponse garde la forme commune à tous les référentiels. */
    private static Map<String, Object> motif(ResultSet r) throws SQLException {
        Map<String, Object> attributs = new LinkedHashMap<>();
        attributs.put("codeCrl", r.getInt("code_crl"));
        attributs.put("exigeDateCompromission", r.getBoolean("exige_date_compromission"));
        attributs.put("descriptionFr", r.getString("description_fr"));
        attributs.put("descriptionEn", r.getString("description_en"));
        return attributs;
    }

    /** Cause d'incident : portée (clé ou non) et section du plan de compromission, vide si aucune. */
    private static Map<String, Object> cause(ResultSet r) throws SQLException {
        Map<String, Object> attributs = new LinkedHashMap<>();
        attributs.put("concerneUneCle", r.getBoolean("concerne_cle"));
        String procedure = r.getString("procedure");
        attributs.put("procedure", procedure == null ? "" : procedure);
        attributs.put("descriptionFr", r.getString("description_fr"));
        attributs.put("descriptionEn", r.getString("description_en"));
        return attributs;
    }
}
