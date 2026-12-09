package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.DeciderCachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.DecisionsEnregistrement;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-172 : l'opérateur décide d'un cachet déposé, sous sa propre identité, jamais d'un cachet qui n'attend rien. */
class DeciderCachetOrganisationTest {

    private static final UUID DEMANDE = UUID.randomUUID();
    private static final CachetOrganisation DEPOSE = CachetOrganisation.demander(UUID.randomUUID(),
            new CachetOrganisation.Origine(new IdentifiantOrganisation(UUID.randomUUID()), "CN=Nord", "admin-1", Instant.EPOCH)).deposer(DEMANDE);

    private final CachetsOrganisation cachets = mock(CachetsOrganisation.class);
    private final DecisionsEnregistrement autorite = mock(DecisionsEnregistrement.class);
    private final DeciderCachetOrganisation decider = new DeciderCachetOrganisation(cachets, autorite, () -> new Acteur("operateur-2"));

    @Test
    void l_operateur_ne_voit_que_les_cachets_deposes() {
        when(cachets.parEtat(EtatCachet.DEPOSE)).thenReturn(List.of(DEPOSE));
        assertThat(decider.enAttente()).containsExactly(DEPOSE);
    }

    @Test
    void l_approbation_et_le_refus_portent_la_demande_et_l_operateur() {
        when(cachets.parEtat(EtatCachet.DEPOSE)).thenReturn(List.of(DEPOSE));
        decider.approuver(DEPOSE.id());
        verify(autorite).approuver(DEMANDE, "operateur-2");
        decider.refuser(DEPOSE.id(), "documents-incomplets");
        verify(autorite).refuser(DEMANDE, "operateur-2", "documents-incomplets");
    }

    @Test
    void un_cachet_qui_n_attend_pas_de_decision_n_est_pas_transmis() {
        when(cachets.parEtat(EtatCachet.DEPOSE)).thenReturn(List.of(DEPOSE));
        UUID autre = UUID.randomUUID();
        assertThat(assertThrows(DecisionCachetRefusee.class, () -> decider.approuver(autre)).type()).isEqualTo("cachet-sans-demande-en-attente");
        assertThrows(DecisionCachetRefusee.class, () -> decider.refuser(autre, "documents-incomplets"));
        verifyNoInteractions(autorite);
    }

    @Test
    void les_motifs_sont_ceux_de_l_autorite() {
        var motif = new DecisionsEnregistrement.MotifRefus("identite-non-verifiee", Map.of("fr", "Identité non vérifiée"), 1);
        when(autorite.motifs()).thenReturn(List.of(motif));
        assertThat(decider.motifs()).containsExactly(motif);
    }
}
