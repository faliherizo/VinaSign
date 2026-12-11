package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/** VS-155, console : une recherche bornée, une période en jours UTC dont le dernier est inclus, un curseur de rang exclusif. */
class RechercheJournalDomaineTest {

    private static final LocalDate JOUR = LocalDate.parse("2026-12-05");

    private static RechercheJournal recherche(OptionalLong avant, int limite) {
        return new RechercheJournal(Optional.empty(), RechercheJournal.Periode.TOUTE, avant, limite);
    }

    private static List<Entree> entrees(int nombre) {
        List<Entree> chaine = new ArrayList<>();
        Entree derniere = null;
        for (int i = 0; i < nombre; i++) {
            derniere = Entree.suivante(derniere, Instant.parse("2026-12-05T10:00:00Z"), new CodeOperation("certificat-emis"),
                    new Reference("systeme"), new Reference("certificat:0a"), Details.AUCUN);
            chaine.add(0, derniere);
        }
        return chaine;
    }

    @Test
    void la_limite_va_de_1_a_200_et_le_curseur_commence_au_rang_1() {
        assertThat(recherche(OptionalLong.empty(), 1).limite()).isEqualTo(1);
        assertThat(recherche(OptionalLong.of(1), RechercheJournal.LIMITE_MAXIMALE).avant()).hasValue(1);
        assertThat(RechercheJournal.LIMITE_PAR_DEFAUT).isEqualTo(50);
        assertThat(RechercheJournal.LIMITE_MAXIMALE).isEqualTo(200);
        assertThatThrownBy(() -> recherche(OptionalLong.empty(), 0)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Limite : entre 1 et 200.");
        assertThatThrownBy(() -> recherche(OptionalLong.empty(), 201)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> recherche(OptionalLong.of(0), 10)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Curseur : rang à partir de 1.");
    }

    @Test
    void chaque_composante_est_exigee() {
        var toute = RechercheJournal.Periode.TOUTE;
        assertThatNullPointerException().isThrownBy(() -> new RechercheJournal(null, toute, OptionalLong.empty(), 1));
        assertThatNullPointerException().isThrownBy(() -> new RechercheJournal(Optional.empty(), null, OptionalLong.empty(), 1));
        assertThatNullPointerException().isThrownBy(() -> new RechercheJournal(Optional.empty(), toute, null, 1));
        assertThatNullPointerException().isThrownBy(() -> new RechercheJournal.Periode(null, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> new RechercheJournal.Periode(Optional.empty(), null));
        assertThatNullPointerException().isThrownBy(() -> new RechercheJournal.Page(List.of(), null));
    }

    @Test
    void la_periode_va_de_minuit_utc_du_premier_jour_a_minuit_utc_du_lendemain_du_dernier() {
        var periode = new RechercheJournal.Periode(Optional.of(JOUR), Optional.of(JOUR));
        assertThat(periode.debut()).hasValue(Instant.parse("2026-12-05T00:00:00Z"));
        assertThat(periode.fin()).hasValue(Instant.parse("2026-12-06T00:00:00Z"));
        assertThat(RechercheJournal.Periode.TOUTE.debut()).isEmpty();
        assertThat(RechercheJournal.Periode.TOUTE.fin()).isEmpty();
        assertThat(new RechercheJournal.Periode(Optional.empty(), Optional.of(JOUR)).fin()).isPresent();
        assertThat(new RechercheJournal.Periode(Optional.of(JOUR), Optional.empty()).debut()).isPresent();
    }

    @Test
    void une_periode_dont_le_debut_suit_la_fin_est_refusee() {
        assertThatThrownBy(() -> new RechercheJournal.Periode(Optional.of(JOUR.plusDays(1)), Optional.of(JOUR)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("précède");
    }

    @Test
    void une_entree_de_plus_que_la_limite_annonce_la_suite_par_le_rang_de_la_derniere_rendue() {
        List<Entree> lues = entrees(4);
        RechercheJournal.Page page = recherche(OptionalLong.empty(), 3).page(lues);
        assertThat(page.entrees()).extracting(Entree::rang).containsExactly(4L, 3L, 2L);
        assertThat(page.suivant()).hasValue(2);
    }

    @Test
    void sans_entree_supplementaire_il_n_y_a_pas_de_suite() {
        assertThat(recherche(OptionalLong.empty(), 3).page(entrees(3)).suivant()).isEmpty();
        assertThat(recherche(OptionalLong.empty(), 3).page(entrees(2)).entrees()).hasSize(2);
        assertThat(recherche(OptionalLong.empty(), 3).page(List.of()).suivant()).isEmpty();
    }
}
