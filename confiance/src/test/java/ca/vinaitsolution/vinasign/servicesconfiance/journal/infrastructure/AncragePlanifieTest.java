package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.AncrerJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Chaque passage planifié ancre ; une TSA qui refuse laisse la tête pour le passage suivant, sans faire tomber la planification. */
class AncragePlanifieTest {

    private final List<Entree> journal = new ArrayList<>();
    private final List<Ancrage> ancres = new ArrayList<>();
    private boolean enPanne;

    private final JournalOperations operations = new JournalOperations() {
        @Override
        public Optional<Entree> derniere() {
            return journal.isEmpty() ? Optional.empty() : Optional.of(journal.get(journal.size() - 1));
        }

        @Override
        public void ajouter(Entree entree) {
            journal.add(entree);
        }

        @Override
        public List<Entree> lire(long depuis, int limite) {
            return List.of();
        }

        @Override
        public List<Entree> rechercher(RechercheJournal recherche, int nombre) {
            return List.of();
        }
    };

    private final AncrerJournal ancrer = new AncrerJournal(operations, new AncragesJournal() {
        @Override
        public Optional<Ancrage> dernier() {
            return ancres.isEmpty() ? Optional.empty() : Optional.of(ancres.get(ancres.size() - 1));
        }

        @Override
        public void ajouter(Ancrage ancrage) {
            ancres.add(ancrage);
        }

        @Override
        public List<Ancrage> entre(long premier, long dernier) {
            return ancres;
        }
    }, new HorodatageJournal() {
        @Override
        public JetonHorodatage horodater(Empreinte empreinte) {
            if (enPanne) {
                throw new HorodatageIndisponible("essai", null);
            }
            return new JetonHorodatage(new byte[] {1}, Instant.EPOCH);
        }

        @Override
        public List<byte[]> certificats() {
            return List.of();
        }
    }, new ConsignerOperation(operations, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)));

    @Test
    void le_passage_planifie_ancre_la_tete_et_survit_a_une_tsa_indisponible() {
        new ConsignerOperation(operations, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)).consigner(new CodeOperation("certificat-emis"),
                new Reference("systeme"), new Reference("certificat:0a"), Details.AUCUN);
        AncragePlanifie planifie = new AncragePlanifie(ancrer);
        enPanne = true;
        assertThatCode(planifie::ancrer).doesNotThrowAnyException();
        assertThat(ancres).isEmpty();
        enPanne = false;
        planifie.ancrer();
        assertThat(ancres).hasSize(1);
    }
}
