package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier.Nature;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import org.junit.jupiter.api.Test;

/** VS-172 : chaque refus d'une décision a sa nature (donc son statut HTTP) et un type stable pour l'interface. */
class DecisionCachetRefuseeTest {

    @Test
    void chaque_refus_a_sa_nature_et_son_type() {
        assertThat(DecisionCachetRefusee.cachetsInactifs()).extracting(e -> e.nature(), e -> e.type())
                .containsExactly(Nature.INTROUVABLE, "cachets-organisation-inactifs");
        assertThat(DecisionCachetRefusee.sansDemandeEnAttente()).extracting(e -> e.nature(), e -> e.type())
                .containsExactly(Nature.INTROUVABLE, "cachet-sans-demande-en-attente");
        assertThat(DecisionCachetRefusee.approbateurNonDistinct()).extracting(e -> e.nature(), e -> e.type())
                .containsExactly(Nature.INTERDIT, "approbateur-non-distinct");
        assertThat(DecisionCachetRefusee.dejaDecidee()).extracting(e -> e.nature(), e -> e.type())
                .containsExactly(Nature.CONFLIT, "demande-deja-decidee");
        assertThat(DecisionCachetRefusee.motifInconnu()).extracting(e -> e.nature(), e -> e.type())
                .containsExactly(Nature.INVALIDE, "motif-refus-inconnu");
        assertThat(DecisionCachetRefusee.approbateurNonDistinct().getMessage()).contains("différer du demandeur");
    }
}
