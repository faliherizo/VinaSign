package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.AutoriteDeCertification;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.DemandesCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.Dossier;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.JournalEnregistrement;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.MotifsDeRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.PreuveDePossession;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeDejaDecidee;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.EtatDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetInadmissible;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.PolitiqueEnregistrement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EnregistrementApplicationTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-01T10:00:00Z");
    private static final Clock HORLOGE = Clock.fixed(MAINTENANT, ZoneOffset.UTC);
    private static final Operateur DEMANDEUR = new Operateur("op-1");
    private static final Operateur APPROBATEUR = new Operateur("op-2");
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    /** Conservation en mémoire, avec la même règle que la table : une décision ne s'inscrit que sur une demande en attente. */
    static final class Demandes implements DemandesCertificat {
        final Map<UUID, Dossier> dossiers = new HashMap<>();

        @Override
        public void enregistrer(DemandeCertificat demande) {
            dossiers.put(demande.id(), new Dossier(demande, Optional.empty()));
        }

        @Override
        public Optional<Dossier> trouver(UUID id) {
            return Optional.ofNullable(dossiers.get(id));
        }

        @Override
        public void decider(DemandeCertificat decidee) {
            if (dossiers.get(decidee.id()).demande().etat() != EtatDemande.EN_ATTENTE) {
                throw new DemandeDejaDecidee();
            }
            dossiers.put(decidee.id(), new Dossier(decidee, Optional.empty()));
        }

        @Override
        public void annuler(DemandeCertificat approuvee) {
            DemandeCertificat d = approuvee;
            dossiers.put(d.id(), new Dossier(new DemandeCertificat(d.id(), d.objet(), d.depot(), Optional.empty()), Optional.empty()));
        }

        @Override
        public void delivrer(UUID id, CertificatEmis certificat) {
            dossiers.put(id, new Dossier(dossiers.get(id).demande(), Optional.of(certificat)));
        }
    }

    static final class Journal implements JournalEnregistrement {
        final List<String> traces = new ArrayList<>();

        @Override
        public void deposee(DemandeCertificat demande) {
            traces.add("deposee " + demande.id());
        }

        @Override
        public void approuvee(DemandeCertificat demande, CertificatEmis certificat) {
            traces.add("approuvee " + demande.etat().code() + " " + certificat.numero());
        }

        @Override
        public void refusee(DemandeCertificat demande) {
            traces.add("refusee " + demande.decision().orElseThrow().motif().orElseThrow().code());
        }
    }

    static final class Motifs implements MotifsDeRefus {
        @Override
        public boolean actif(MotifRefus motif) {
            return motif.code().equals("pieces-insuffisantes");
        }

        @Override
        public List<Libelle> actifs() {
            return List.of(new Libelle("pieces-insuffisantes", Map.of("fr", "Pièces"), 10));
        }
    }

    private final Demandes demandes = new Demandes();
    private final Journal journal = new Journal();
    private final List<ObjetDemande> emissions = new ArrayList<>();
    private RuntimeException panneAutorite;

    private final AutoriteDeCertification autorite = objet -> {
        if (panneAutorite != null) {
            throw panneAutorite;
        }
        emissions.add(objet);
        return new CertificatEmis("1a", new byte[] {3});
    };

    private final PreuveDePossession preuve = csr -> {
        if (csr.length == 0) {
            throw new PreuveDePossession.DemandeIllisible();
        }
        return new byte[] {42};
    };

    private final DeposerDemande deposer = new DeposerDemande(new PolitiqueEnregistrement(Map.of("signatures", Set.of("cachet"))),
            preuve, new DeposerDemande.Collaborateurs(demandes, journal, () -> ID, HORLOGE));
    private final DeciderDemande decider = new DeciderDemande(demandes, autorite, new Motifs(),
            new DeciderDemande.Traces(journal, HORLOGE));
    private final ConsulterDemandes consulter = new ConsulterDemandes(demandes, new Motifs());

    private DemandeCertificat deposer(String profil, byte[] csr) {
        return deposer.deposer(new DeposerDemande.Requete("signatures", profil, "CN=Clinique", csr, DEMANDEUR));
    }

    @Test
    void le_depot_conserve_la_cle_prouvee_et_le_sujet_fourni_puis_trace() {
        DemandeCertificat d = deposer("cachet", new byte[] {1});
        assertThat(d.id()).isEqualTo(ID);
        assertThat(d.objet().cle()).containsExactly(42);
        assertThat(d.objet().sujet()).isEqualTo("CN=Clinique");
        assertThat(d.depot().demandeur()).isEqualTo(DEMANDEUR);
        assertThat(d.depot().le()).isEqualTo(MAINTENANT);
        assertThat(consulter.dossier(ID).demande()).isEqualTo(d);
        assertThat(journal.traces).containsExactly("deposee " + ID);
    }

    @Test
    void un_profil_ferme_ou_une_demande_illisible_n_est_ni_conserve_ni_trace() {
        assertThatThrownBy(() -> deposer("ac-emettrice", new byte[] {1})).isInstanceOf(ObjetInadmissible.class);
        assertThatThrownBy(() -> deposer("cachet", new byte[0])).isInstanceOf(PreuveDePossession.DemandeIllisible.class)
                .hasMessage("Demande PKCS#10 illisible ou non signée par sa clé.");
        assertThat(demandes.dossiers).isEmpty();
        assertThat(journal.traces).isEmpty();
    }

    @Test
    void l_approbation_emet_le_certificat_le_delivre_et_trace() {
        deposer("cachet", new byte[] {1});
        CertificatEmis certificat = decider.approuver(ID, APPROBATEUR);
        assertThat(certificat.numero()).isEqualTo("1a");
        assertThat(emissions).singleElement().extracting(ObjetDemande::profil).isEqualTo("cachet");
        Dossier dossier = consulter.dossier(ID);
        assertThat(dossier.demande().etat()).isEqualTo(EtatDemande.APPROUVEE);
        assertThat(dossier.demande().decision().orElseThrow().le()).isEqualTo(MAINTENANT);
        assertThat(dossier.certificat()).contains(certificat);
        assertThat(journal.traces).containsExactly("deposee " + ID, "approuvee approuvee 1a");
    }

    @Test
    void une_emission_en_echec_remet_la_demande_en_attente() {
        deposer("cachet", new byte[] {1});
        panneAutorite = new IllegalStateException("module indisponible");
        assertThatThrownBy(() -> decider.approuver(ID, APPROBATEUR)).isSameAs(panneAutorite);
        assertThat(consulter.dossier(ID).demande().etat()).isEqualTo(EtatDemande.EN_ATTENTE);
        assertThat(journal.traces).containsExactly("deposee " + ID);
        panneAutorite = null;
        assertThat(decider.approuver(ID, APPROBATEUR).numero()).isEqualTo("1a");
    }

    @Test
    void une_seconde_decision_est_refusee_sans_seconde_emission() {
        deposer("cachet", new byte[] {1});
        decider.approuver(ID, APPROBATEUR);
        assertThatThrownBy(() -> decider.approuver(ID, new Operateur("op-3"))).isInstanceOf(DemandeDejaDecidee.class);
        assertThat(emissions).hasSize(1);
    }

    @Test
    void le_refus_exige_un_motif_actif_du_referentiel() {
        deposer("cachet", new byte[] {1});
        assertThatThrownBy(() -> decider.refuser(ID, APPROBATEUR, new MotifRefus("motif-invente"))).isInstanceOf(MotifInconnu.class)
                .hasMessage("Motif de refus absent du référentiel ou inactif.");
        assertThat(consulter.dossier(ID).demande().etat()).isEqualTo(EtatDemande.EN_ATTENTE);
        DemandeCertificat refusee = decider.refuser(ID, APPROBATEUR, new MotifRefus("pieces-insuffisantes"));
        assertThat(refusee.etat()).isEqualTo(EtatDemande.REFUSEE);
        assertThat(consulter.dossier(ID).demande()).isEqualTo(refusee);
        assertThat(journal.traces).containsExactly("deposee " + ID, "refusee pieces-insuffisantes");
        assertThat(emissions).isEmpty();
    }

    @Test
    void une_demande_inconnue_est_introuvable_et_les_motifs_se_consultent() {
        UUID inconnue = UUID.randomUUID();
        assertThatThrownBy(() -> decider.approuver(inconnue, APPROBATEUR)).isInstanceOf(DemandeIntrouvable.class)
                .hasMessage("Demande introuvable.");
        assertThatThrownBy(() -> decider.refuser(inconnue, APPROBATEUR, new MotifRefus("pieces-insuffisantes")))
                .isInstanceOf(DemandeIntrouvable.class);
        assertThatThrownBy(() -> consulter.dossier(inconnue)).isInstanceOf(DemandeIntrouvable.class);
        assertThat(consulter.motifs()).extracting(MotifsDeRefus.Libelle::code).containsExactly("pieces-insuffisantes");
    }

    @Test
    void le_certificat_delivre_est_copie() {
        byte[] der = {5};
        CertificatEmis c = new CertificatEmis("1", der);
        der[0] = 6;
        assertThat(c.der()).containsExactly(5);
        c.der()[0] = 7;
        assertThat(c.der()).containsExactly(5);
        assertThatThrownBy(() -> new CertificatEmis(null, der)).hasMessage("numéro de série");
        assertThatThrownBy(() -> new CertificatEmis("1", null)).hasMessage("certificat");
    }
}
