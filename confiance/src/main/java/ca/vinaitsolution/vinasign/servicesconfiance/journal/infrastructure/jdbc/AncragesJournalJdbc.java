package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Jetons d'ancrage en table {@code confiance.ancrage_journal} : un par rang ancré, rang du journal existant (clé
 * étrangère), ajout seulement (déclencheur, changeset 015).
 */
public class AncragesJournalJdbc implements AncragesJournal {

    private static final String COLONNES = "rang, tete, instant, jeton";

    private final JdbcClient jdbc;

    public AncragesJournalJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Ancrage> dernier() {
        return jdbc.sql("select " + COLONNES + " from ancrage_journal order by rang desc limit 1")
                .query(AncragesJournalJdbc::ancrage).optional();
    }

    @Override
    public void ajouter(Ancrage a) {
        try {
            jdbc.sql("insert into ancrage_journal (" + COLONNES + ") values (:rang, :tete, :instant, :jeton)")
                    .param("rang", a.rang())
                    .param("tete", a.tete().hex())
                    .param("instant", OffsetDateTime.ofInstant(a.jeton().instant(), ZoneOffset.UTC))
                    .param("jeton", a.jeton().der())
                    .update();
        } catch (DuplicateKeyException dejaFait) {
            throw new AncrageDejaFait(a.rang(), dejaFait);
        }
    }

    @Override
    public List<Ancrage> entre(long premier, long dernier) {
        return jdbc.sql("select " + COLONNES + " from ancrage_journal where rang between :premier and :dernier order by rang")
                .param("premier", premier)
                .param("dernier", dernier)
                .query(AncragesJournalJdbc::ancrage).list();
    }

    private static Ancrage ancrage(ResultSet r, int ligne) throws SQLException {
        return new Ancrage(r.getLong("rang"), new Empreinte(r.getString("tete")),
                new JetonHorodatage(r.getBytes("jeton"), r.getObject("instant", OffsetDateTime.class).toInstant()));
    }
}
