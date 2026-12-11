package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Journal en table {@code confiance.journal_operation}. Les rangs et les liens sont uniques ; un déclencheur refuse
 * toute modification et toute suppression, y compris au propriétaire du schéma (changeset 002).
 */
public class JournalOperationsJdbc implements JournalOperations {

    private static final String COLONNES = "rang, instant, operation, acteur, objet, details, precedente, empreinte";

    private final JdbcClient jdbc;

    public JournalOperationsJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Entree> derniere() {
        return jdbc.sql("select " + COLONNES + " from journal_operation order by rang desc limit 1")
                .query(JournalOperationsJdbc::entree).optional();
    }

    @Override
    public void ajouter(Entree e) {
        try {
            jdbc.sql("insert into journal_operation (" + COLONNES + ") values (:rang, :instant, :operation, :acteur, :objet, "
                            + ":details, :precedente, :empreinte)")
                    .param("rang", e.rang())
                    .param("instant", OffsetDateTime.ofInstant(e.instant(), ZoneOffset.UTC))
                    .param("operation", e.operation().valeur())
                    .param("acteur", e.acteur().valeur())
                    .param("objet", e.objet().valeur())
                    .param("details", e.details().canonique())
                    .param("precedente", e.precedente().hex())
                    .param("empreinte", e.empreinte().hex())
                    .update();
        } catch (DuplicateKeyException conflit) {
            throw new RangDejaPris(e.rang(), conflit);
        } catch (DataIntegrityViolationException inconnue) {
            // Seule contrainte restante une fois le domaine validé : la clé étrangère vers le référentiel.
            throw new OperationInconnue(e.operation().valeur(), inconnue);
        }
    }

    @Override
    public List<Entree> lire(long depuis, int limite) {
        return jdbc.sql("select " + COLONNES + " from journal_operation where rang >= :depuis order by rang limit :limite")
                .param("depuis", depuis)
                .param("limite", limite)
                .query(JournalOperationsJdbc::entree).list();
    }

    /** Filtres absents : paramètre nul, condition neutralisée ; les valeurs sont liées, jamais concaténées. */
    @Override
    public List<Entree> rechercher(RechercheJournal recherche, int nombre) {
        return jdbc.sql("select " + COLONNES + " from journal_operation "
                        + "where (cast(:operation as varchar) is null or operation = :operation) "
                        + "and (cast(:du as timestamptz) is null or instant >= :du) "
                        + "and (cast(:au as timestamptz) is null or instant < :au) "
                        + "and (cast(:avant as bigint) is null or rang < :avant) "
                        + "order by rang desc limit :nombre")
                .param("operation", recherche.operation().map(CodeOperation::valeur).orElse(null), Types.VARCHAR)
                .param("du", horodatage(recherche.periode().debut().orElse(null)), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("au", horodatage(recherche.periode().fin().orElse(null)), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("avant", recherche.avant().isPresent() ? recherche.avant().getAsLong() : null, Types.BIGINT)
                .param("nombre", nombre)
                .query(JournalOperationsJdbc::entree).list();
    }

    private static OffsetDateTime horodatage(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Entree entree(ResultSet r, int ligne) throws SQLException {
        return new Entree(r.getLong("rang"), r.getObject("instant", OffsetDateTime.class).toInstant(),
                new CodeOperation(r.getString("operation")), new Reference(r.getString("acteur")),
                new Reference(r.getString("objet")), Details.depuisCanonique(r.getString("details")),
                new Empreinte(r.getString("precedente")), new Empreinte(r.getString("empreinte")));
    }
}
