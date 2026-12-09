package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EnregistrementDomaineTest {

    private static final Instant DEPOT = Instant.parse("2026-12-01T10:00:00Z");
    private static final Operateur DEMANDEUR = new Operateur("op-demandeur");
    private static final Operateur APPROBATEUR = new Operateur("op-approbateur");
    private static final ObjetDemande OBJET = new ObjetDemande("signatures", "cachet-organisation", "CN=Clinique", new byte[] {1, 2});

    private static DemandeCertificat deposee() {
        return DemandeCertificat.deposer(UUID.randomUUID(), OBJET, new Depot(DEMANDEUR, DEPOT));
    }

    @Test
    void une_demande_deposee_est_en_attente_puis_approuvee_par_un_autre_operateur() {
        DemandeCertificat demande = deposee();
        assertThat(demande.etat()).isEqualTo(EtatDemande.EN_ATTENTE);
        assertThat(demande.decision()).isEmpty();
        Instant le = DEPOT.plusSeconds(60);
        DemandeCertificat approuvee = demande.approuver(APPROBATEUR, le);
        assertThat(approuvee.etat()).isEqualTo(EtatDemande.APPROUVEE);
        assertThat(approuvee.decision()).contains(new Decision(APPROBATEUR, le, Optional.empty()));
        assertThat(approuvee.id()).isEqualTo(demande.id());
        assertThat(approuvee.objet()).isSameAs(OBJET);
        assertThat(approuvee.depot()).isEqualTo(demande.depot());
        assertThat(demande.etat()).as("immuable").isEqualTo(EtatDemande.EN_ATTENTE);
    }

    @Test
    void un_refus_porte_son_motif() {
        MotifRefus motif = new MotifRefus("pieces-insuffisantes");
        DemandeCertificat refusee = deposee().refuser(APPROBATEUR, motif, DEPOT);
        assertThat(refusee.etat()).isEqualTo(EtatDemande.REFUSEE);
        assertThat(refusee.decision().orElseThrow().motif()).contains(motif);
        assertThat(refusee.decision().orElseThrow().issue()).isEqualTo(EtatDemande.REFUSEE);
    }

    @Test
    void le_demandeur_ne_decide_jamais_sa_propre_demande() {
        DemandeCertificat demande = deposee();
        assertThatThrownBy(() -> demande.approuver(new Operateur("op-demandeur"), DEPOT)).isInstanceOf(ApprobateurNonDistinct.class)
                .isInstanceOf(EnregistrementRefuse.class).hasMessage("L'approbateur doit différer du demandeur.");
        assertThatThrownBy(() -> demande.refuser(DEMANDEUR, new MotifRefus("sujet-incorrect"), DEPOT))
                .isInstanceOf(ApprobateurNonDistinct.class);
    }

    @Test
    void une_demande_ne_se_decide_qu_une_fois() {
        DemandeCertificat approuvee = deposee().approuver(APPROBATEUR, DEPOT);
        assertThatThrownBy(() -> approuvee.approuver(new Operateur("op-tiers"), DEPOT)).isInstanceOf(DemandeDejaDecidee.class)
                .hasMessage("Demande déjà décidée.");
        assertThatThrownBy(() -> approuvee.refuser(new Operateur("op-tiers"), new MotifRefus("demande-en-double"), DEPOT))
                .isInstanceOf(DemandeDejaDecidee.class);
    }

    @Test
    void la_politique_n_ouvre_que_les_profils_declares_par_ac() {
        var politique = new PolitiqueEnregistrement(Map.of("signatures", Set.of("cachet-organisation")));
        assertThat(politique.exigerAdmissible(OBJET)).isSameAs(OBJET);
        assertThatThrownBy(() -> politique.exigerAdmissible(new ObjetDemande("signatures", "ac-emettrice", "CN=X", new byte[0])))
                .isInstanceOf(ObjetInadmissible.class)
                .hasMessage("Profil « ac-emettrice » de l'AC « signatures » non ouvert à l'enregistrement.");
        assertThatThrownBy(() -> politique.exigerAdmissible(new ObjetDemande("infrastructure", "cachet-organisation", "CN=X", new byte[0])))
                .isInstanceOf(ObjetInadmissible.class);
        assertThatThrownBy(() -> new PolitiqueEnregistrement(Map.of()).exigerAdmissible(OBJET)).isInstanceOf(ObjetInadmissible.class);
    }

    @Test
    void les_valeurs_sont_contraintes_et_la_cle_copiee() {
        assertThat(new Operateur("3f2a-9b.c1").reference()).isEqualTo("personnel:3f2a-9b.c1");
        assertThatThrownBy(() -> new Operateur("jean.dupont@clinique.ca")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("dupont");
        assertThatThrownBy(() -> new Operateur("Majuscule")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Operateur("a".repeat(81))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Operateur("a".repeat(80)).identifiant()).hasSize(80);
        assertThatThrownBy(() -> new Operateur(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MotifRefus("Libre texte")).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Motif de refus : code du référentiel attendu.");
        assertThatThrownBy(() -> new MotifRefus(null)).isInstanceOf(NullPointerException.class);
        byte[] cle = {7};
        ObjetDemande objet = new ObjetDemande("a", "p", "CN=X", cle);
        cle[0] = 8;
        assertThat(objet.cle()).containsExactly(7);
        objet.cle()[0] = 9;
        assertThat(objet.cle()).containsExactly(7);
        DemandeCertificat demande = deposee();
        assertThat(demande.reference()).isEqualTo("demande:" + demande.id());
    }

    @Test
    void les_etats_ont_un_code_stable() {
        assertThat(EtatDemande.EN_ATTENTE.code()).isEqualTo("en-attente");
        assertThat(EtatDemande.APPROUVEE.code()).isEqualTo("approuvee");
    }

    @Test
    void les_champs_obligatoires_sont_exiges() {
        Depot depot = new Depot(DEMANDEUR, DEPOT);
        assertThatThrownBy(() -> new Depot(null, DEPOT)).hasMessage("demandeur");
        assertThatThrownBy(() -> new Depot(DEMANDEUR, null)).hasMessage("date de dépôt");
        assertThatThrownBy(() -> new Decision(null, DEPOT, Optional.empty())).hasMessage("approbateur");
        assertThatThrownBy(() -> new Decision(APPROBATEUR, null, Optional.empty())).hasMessage("date de décision");
        assertThatThrownBy(() -> new Decision(APPROBATEUR, DEPOT, null)).hasMessage("motif");
        assertThatThrownBy(() -> new ObjetDemande(null, "p", "s", new byte[0])).hasMessage("autorité");
        assertThatThrownBy(() -> new ObjetDemande("a", null, "s", new byte[0])).hasMessage("profil");
        assertThatThrownBy(() -> new ObjetDemande("a", "p", null, new byte[0])).hasMessage("sujet");
        assertThatThrownBy(() -> new ObjetDemande("a", "p", "s", null)).hasMessage("clé publique");
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> new DemandeCertificat(null, OBJET, depot, Optional.empty())).hasMessage("identifiant");
        assertThatThrownBy(() -> new DemandeCertificat(id, null, depot, Optional.empty())).hasMessage("objet");
        assertThatThrownBy(() -> new DemandeCertificat(id, OBJET, null, Optional.empty())).hasMessage("dépôt");
        assertThatThrownBy(() -> new DemandeCertificat(id, OBJET, depot, null)).hasMessage("décision");
    }
}
