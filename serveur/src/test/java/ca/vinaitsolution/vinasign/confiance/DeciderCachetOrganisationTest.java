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
import ca.vinaitsolution.vinasign.confiance.application.DossierCachet;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.DecisionsEnregistrement;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import ca.vinaitsolution.vinasign.confiance.exploitation.ServicesConfianceEnMemoire;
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
    private final ServicesConfianceEnMemoire annuaire = new ServicesConfianceEnMemoire();
    private final DeciderCachetOrganisation decider = new DeciderCachetOrganisation(cachets, autorite, () -> new Acteur("operateur-2"),
            new DeciderCachetOrganisation.Presentation(new DossierCachet.Emission("signatures", "cachet-organisation"), annuaire));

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
    void chaque_demande_dit_si_la_personne_connectee_peut_decider_et_nomme_le_demandeur_connu() {
        CachetOrganisation parMoi = CachetOrganisation.demander(UUID.randomUUID(), new CachetOrganisation.Origine(
                new IdentifiantOrganisation(UUID.randomUUID()), "CN=Sud", "operateur-2", Instant.EPOCH.plusSeconds(60))).deposer(UUID.randomUUID());
        when(cachets.parEtat(EtatCachet.DEPOSE)).thenReturn(List.of(DEPOSE, parMoi));
        annuaire.retenir("admin-1", "A. Tremblay");

        List<DossierCachet> dossiers = decider.dossiers();
        DossierCachet autre = dossiers.get(0);
        assertThat(autre.cachet()).isEqualTo(DEPOSE);
        assertThat(autre.demandeurNom()).isEqualTo("A. Tremblay");
        assertThat(autre.peutDecider()).isTrue();
        assertThat(autre.raison()).isEmpty();
        assertThat(autre.cleDansLeModule()).isTrue();
        assertThat(autre.emission()).isEqualTo(new DossierCachet.Emission("signatures", "cachet-organisation"));

        DossierCachet moi = decider.dossier(parMoi.id());
        assertThat(moi.demandeeParMoi()).isTrue();
        assertThat(moi.peutDecider()).isFalse();
        assertThat(moi.raison()).contains(DossierCachet.MEME_PERSONNE);
        assertThat(moi.demandeurNom()).isNull();
    }

    @Test
    void une_reference_non_conforme_est_comparee_sous_sa_forme_opaque() {
        CachetOrganisation parUnCourriel = CachetOrganisation.demander(UUID.randomUUID(), new CachetOrganisation.Origine(
                new IdentifiantOrganisation(UUID.randomUUID()), "CN=Est", "Admin@Vina", Instant.EPOCH)).deposer(UUID.randomUUID());
        when(cachets.parEtat(EtatCachet.DEPOSE)).thenReturn(List.of(parUnCourriel));
        DeciderCachetOrganisation memeAdmin = new DeciderCachetOrganisation(cachets, autorite, () -> new Acteur("Admin@Vina"),
                new DeciderCachetOrganisation.Presentation(new DossierCachet.Emission("signatures", "cachet-organisation"), annuaire));
        assertThat(memeAdmin.dossier(parUnCourriel.id()).demandeeParMoi()).isTrue();
        assertThat(decider.dossier(parUnCourriel.id()).demandeeParMoi()).isFalse();
    }

    @Test
    void le_detail_d_une_demande_qui_n_attend_rien_est_introuvable() {
        when(cachets.parEtat(EtatCachet.DEPOSE)).thenReturn(List.of(DEPOSE));
        assertThat(assertThrows(DecisionCachetRefusee.class, () -> decider.dossier(UUID.randomUUID())).type())
                .isEqualTo("cachet-sans-demande-en-attente");
    }

    @Test
    void un_dossier_exige_son_cachet_et_son_emission() {
        DossierCachet.Emission emission = new DossierCachet.Emission("signatures", "cachet-organisation");
        assertThrows(NullPointerException.class, () -> new DossierCachet(null, emission, null, false));
        assertThrows(NullPointerException.class, () -> new DossierCachet(DEPOSE, null, null, false));
        assertThrows(NullPointerException.class, () -> new DossierCachet.Emission(null, "p"));
        assertThrows(NullPointerException.class, () -> new DossierCachet.Emission("a", null));
        CachetOrganisation aDeposer = CachetOrganisation.demander(UUID.randomUUID(), DEPOSE.origine());
        assertThat(new DossierCachet(aDeposer, emission, null, false).cleDansLeModule()).as("clé générée au dépôt seulement").isFalse();
    }

    @Test
    void les_motifs_sont_ceux_de_l_autorite() {
        var motif = new DecisionsEnregistrement.MotifRefus("identite-non-verifiee", Map.of("fr", "Identité non vérifiée"), 1);
        when(autorite.motifs()).thenReturn(List.of(motif));
        assertThat(decider.motifs()).containsExactly(motif);
    }
}
