package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.OperationsSensibles;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.EtatOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.NatureOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Opérations en table {@code confiance.operation_sensible}, avec leur nature lue du référentiel. La décision ne
 * s'inscrit que sur une opération encore proposée (mise à jour conditionnelle) : de deux approbations concurrentes, une
 * seule passe. Les paramètres sont un objet JSON de chaînes, écrit et relu par PostgreSQL.
 */
public class OperationsSensiblesJdbc implements OperationsSensibles {

    private static final String PROPOSEE = EtatOperation.PROPOSEE.code();

    private final JdbcClient jdbc;

    public OperationsSensiblesJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void enregistrer(OperationSensible o) {
        String[] cles = o.parametres().keySet().stream().sorted().toArray(String[]::new);
        String[] valeurs = Arrays.stream(cles).map(o.parametres()::get).toArray(String[]::new);
        jdbc.sql("insert into operation_sensible (id, nature, objet, parametres, proposeur, proposee_le, etat) "
                        + "values (:id, :nature, :objet, jsonb_object(:cles, :valeurs), :proposeur, :le, :etat)")
                .param("id", o.id()).param("nature", o.nature().code()).param("objet", o.objet())
                .param("cles", cles).param("valeurs", valeurs)
                .param("proposeur", o.proposition().par().identifiant()).param("le", horodatage(o.proposition().le()))
                .param("etat", PROPOSEE).update();
    }

    @Override
    public Optional<OperationSensible> trouver(UUID id) {
        Map<String, String> parametres = jdbc.sql("select p.key, p.value from operation_sensible o, jsonb_each_text(o.parametres) p where o.id = :id")
                .param("id", id).query((r, ligne) -> Map.entry(r.getString("key"), r.getString("value"))).list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return jdbc.sql("select o.*, n.role_requis, n.personnes, n.delai from operation_sensible o "
                        + "join nature_operation_sensible n on n.code = o.nature where o.id = :id")
                .param("id", id).query((r, ligne) -> operation(r, parametres)).optional();
    }

    /** Paramètres lus avec l'opération, en deux tableaux alignés (clés triées) : une seule requête pour toute la liste. */
    @Override
    public List<OperationSensible> lister(Optional<EtatOperation> etat, Optional<String> nature, int limite) {
        return jdbc.sql("select o.*, n.role_requis, n.personnes, n.delai, "
                        + "array(select k from jsonb_object_keys(o.parametres) k order by k) as cles, "
                        + "array(select o.parametres ->> k from jsonb_object_keys(o.parametres) k order by k) as valeurs "
                        + "from operation_sensible o join nature_operation_sensible n on n.code = o.nature "
                        + "where (cast(:etat as varchar) is null or o.etat = :etat) and (cast(:nature as varchar) is null or o.nature = :nature) "
                        + "order by o.proposee_le desc, o.id limit :limite")
                .param("etat", etat.map(EtatOperation::code).orElse(null))
                .param("nature", nature.orElse(null))
                .param("limite", limite)
                .query((r, ligne) -> operation(r, parametres(r))).list();
    }

    private static Map<String, String> parametres(ResultSet r) throws SQLException {
        String[] cles = (String[]) r.getArray("cles").getArray();
        String[] valeurs = (String[]) r.getArray("valeurs").getArray();
        Map<String, String> parametres = new LinkedHashMap<>();
        for (int i = 0; i < cles.length; i++) {
            parametres.put(cles[i], valeurs[i]);
        }
        return parametres;
    }

    @Override
    public void decider(OperationSensible decidee) {
        OperationSensible.Decision d = decidee.decision().orElseThrow();
        int lignes = jdbc.sql("update operation_sensible set etat = :etat, decideur = :decideur, decidee_le = :le "
                        + "where id = :id and etat = :proposee")
                .param("etat", decidee.etat().code()).param("decideur", d.par().identifiant()).param("le", horodatage(d.le()))
                .param("id", decidee.id()).param("proposee", PROPOSEE).update();
        if (lignes != 1) {
            throw new ControleRefuse.DejaDecidee();
        }
    }

    @Override
    public void annuler(OperationSensible decidee) {
        jdbc.sql("update operation_sensible set etat = :proposee, decideur = null, decidee_le = null where id = :id and etat = :etat")
                .param("proposee", PROPOSEE).param("id", decidee.id()).param("etat", decidee.etat().code()).update();
    }

    private static OperationSensible operation(ResultSet r, Map<String, String> parametres) throws SQLException {
        var nature = new NatureOperation(r.getString("nature"), r.getString("role_requis"), r.getInt("personnes"), Duration.parse(r.getString("delai")));
        var proposition = new OperationSensible.Proposition(new Decideur(r.getString("proposeur")), instant(r.getObject("proposee_le", OffsetDateTime.class)));
        String decideur = r.getString("decideur");
        Optional<OperationSensible.Decision> decision = decideur == null ? Optional.empty()
                : Optional.of(new OperationSensible.Decision(new Decideur(decideur), instant(r.getObject("decidee_le", OffsetDateTime.class))));
        EtatOperation etat = EtatOperation.depuisCode(r.getString("etat"));
        return new OperationSensible(r.getObject("id", UUID.class), nature, r.getString("objet"), parametres, proposition, etat, decision);
    }

    private static Instant instant(OffsetDateTime t) {
        return t.toInstant();
    }

    private static OffsetDateTime horodatage(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
