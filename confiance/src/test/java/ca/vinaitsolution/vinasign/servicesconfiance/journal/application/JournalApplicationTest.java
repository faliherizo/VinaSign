package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations.RangDejaPris;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class JournalApplicationTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-05T12:00:00Z");
    private final JournalEnMemoire journal = new JournalEnMemoire();
    private final ConsignerOperation consigner = new ConsignerOperation(journal, Clock.fixed(MAINTENANT, ZoneOffset.UTC));

    private Entree consigner() {
        return consigner.consigner(new CodeOperation("certificat-emis"), new Reference("systeme"),
                new Reference("certificat:0a"), Details.AUCUN);
    }

    @Test
    void consigner_enchaine_sur_la_derniere_entree_a_l_instant_de_l_horloge() {
        Entree premiere = consigner();
        Entree seconde = consigner();
        assertThat(premiere.rang()).isEqualTo(1);
        assertThat(premiere.instant()).isEqualTo(MAINTENANT);
        assertThat(seconde.precedente()).isEqualTo(premiere.empreinte());
        assertThat(journal.entrees).containsExactly(premiere, seconde);
    }

    @Test
    void un_conflit_de_rang_relance_l_ecriture_sur_la_nouvelle_tete() {
        journal.conflitsAProvoquer = ConsignerOperation.ESSAIS - 1;
        assertThat(consigner().rang()).isEqualTo(1);
        assertThat(journal.entrees).hasSize(1);
    }

    @Test
    void au_dela_des_essais_l_operation_echoue_plutot_que_de_rester_sans_trace() {
        journal.conflitsAProvoquer = ConsignerOperation.ESSAIS;
        assertThatThrownBy(this::consigner).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non consignée").hasCauseInstanceOf(RangDejaPris.class);
        assertThat(journal.entrees).isEmpty();
    }

    @Test
    void la_verification_complete_parcourt_le_journal_page_par_page() {
        for (int i = 0; i < 5; i++) {
            consigner();
        }
        var verification = new ConsulterJournal(journal, 2).verifierTout();
        assertThat(verification.integre()).isTrue();
        assertThat(verification.entrees()).isEqualTo(5);
        assertThat(verification.tete()).isEqualTo(journal.entrees.get(4).empreinte());
        assertThat(journal.lectures).containsExactly(1L, 3L, 5L);
    }

    @Test
    void une_page_pleine_suivie_d_une_page_vide_termine_la_verification() {
        for (int i = 0; i < 4; i++) {
            consigner();
        }
        assertThat(new ConsulterJournal(journal, 2).verifierTout().entrees()).isEqualTo(4);
        assertThat(journal.lectures).containsExactly(1L, 3L, 5L);
    }

    @Test
    void la_verification_s_arrete_a_la_premiere_rupture() {
        for (int i = 0; i < 5; i++) {
            consigner();
        }
        Entree e = journal.entrees.get(1);
        journal.entrees.set(1, new Entree(e.rang(), e.instant().plusSeconds(1), e.operation(), e.acteur(), e.objet(),
                e.details(), e.precedente(), e.empreinte()));
        var verification = new ConsulterJournal(journal, 2).verifierTout();
        assertThat(verification.integre()).isFalse();
        assertThat(verification.rupture()).hasValue(2);
        assertThat(journal.lectures).containsExactly(1L);
    }

    @Test
    void un_journal_vide_est_integre() {
        var verification = new ConsulterJournal(journal, 2).verifierTout();
        assertThat(verification.integre()).isTrue();
        assertThat(verification.tete()).isEqualTo(Empreinte.ORIGINE);
    }

    @Test
    void un_extrait_est_verifie_et_ses_bornes_controlees() {
        for (int i = 0; i < 3; i++) {
            consigner();
        }
        ConsulterJournal consulter = new ConsulterJournal(journal, 2);
        var extrait = consulter.extrait(2, 2);
        assertThat(extrait.entrees()).extracting(Entree::rang).containsExactly(2L, 3L);
        assertThat(extrait.verification().integre()).isTrue();
        assertThat(consulter.extrait(1, 1).entrees()).hasSize(1);
        for (long[] invalide : List.of(new long[] {0, 1}, new long[] {1, 0}, new long[] {1, 3})) {
            assertThatThrownBy(() -> consulter.extrait(invalide[0], (int) invalide[1])).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> new ConsulterJournal(journal, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new ConsulterJournal(journal, 1).extrait(1, 1).entrees()).hasSize(1);
    }

    @Test
    void la_recherche_lit_une_entree_de_plus_que_la_limite_pour_annoncer_la_suite() {
        for (int i = 0; i < 3; i++) {
            consigner();
        }
        var recherche = new RechercheJournal(Optional.of(new CodeOperation("certificat-emis")), RechercheJournal.Periode.TOUTE,
                OptionalLong.empty(), 2);
        var page = new ConsulterJournal(journal, 2).rechercher(recherche);
        assertThat(page.entrees()).extracting(Entree::rang).containsExactly(3L, 2L);
        assertThat(page.suivant()).hasValue(2);
        var suite = new ConsulterJournal(journal, 2).rechercher(new RechercheJournal(Optional.empty(), RechercheJournal.Periode.TOUTE,
                page.suivant(), 2));
        assertThat(suite.entrees()).extracting(Entree::rang).containsExactly(1L);
        assertThat(suite.suivant()).isEmpty();
    }
}
