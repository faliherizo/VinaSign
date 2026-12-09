package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.AutoriteDeCertification;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.JournalEmissionIndividuelle;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.PreuveDePossession;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.AttestationIdentite;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.AttestationIrrecevable;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetInadmissible;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.PolitiqueIndividuelle;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** VS-173 — émission individuelle : politique avant émission, preuve de possession, trace de l'attestation après. */
class EmettreCertificatIndividuelTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-06T12:00:00Z");
    private static final Operateur PLATEFORME = new Operateur("plateforme");
    private static final CertificatEmis EMIS = new CertificatEmis("2a", new byte[] {9});

    private record Trace(Operateur demandeur, ObjetDemande objet, AttestationIdentite attestation, CertificatEmis certificat) {
    }

    private final List<ObjetDemande> emissions = new ArrayList<>();
    private final List<Trace> traces = new ArrayList<>();
    private final AutoriteDeCertification autorite = objet -> {
        emissions.add(objet);
        return EMIS;
    };
    private final PreuveDePossession preuve = csr -> {
        if (csr.length == 0) {
            throw new PreuveDePossession.DemandeIllisible();
        }
        return new byte[] {7, 7};
    };
    private final JournalEmissionIndividuelle journal = (d, o, a, c) -> traces.add(new Trace(d, o, a, c));

    private EmettreCertificatIndividuel cas(AutoriteDeCertification ac) {
        return new EmettreCertificatIndividuel(new PolitiqueIndividuelle(Map.of("signatures", Set.of("certificat-individuel")), Set.of("eleve"),
                Duration.ofMinutes(15)), preuve, ac, new EmettreCertificatIndividuel.Traces(journal, Clock.fixed(MAINTENANT, ZoneOffset.UTC)));
    }

    private static EmettreCertificatIndividuel.Requete requete(String profil, byte[] csr, Instant verifieeLe) {
        return new EmettreCertificatIndividuel.Requete("signatures", profil, "CN=Personne Essai", csr,
                new AttestationIdentite("fournisseur-essai", "document", "eleve", "verif-1", verifieeLe), PLATEFORME);
    }

    @Test
    void le_certificat_est_emis_pour_la_cle_prouvee_puis_l_attestation_est_tracee() {
        assertThat(cas(autorite).emettre(requete("certificat-individuel", new byte[] {1}, MAINTENANT.minusSeconds(30)))).isSameAs(EMIS);
        assertThat(emissions).singleElement().satisfies(o -> {
            assertThat(o.cle()).containsExactly(7, 7);
            assertThat(o.sujet()).isEqualTo("CN=Personne Essai");
            assertThat(o.profil()).isEqualTo("certificat-individuel");
        });
        assertThat(traces).singleElement().satisfies(t -> {
            assertThat(t.demandeur()).isEqualTo(PLATEFORME);
            assertThat(t.objet()).isSameAs(emissions.get(0));
            assertThat(t.attestation().reference()).isEqualTo("verif-1");
            assertThat(t.certificat()).isSameAs(EMIS);
        });
    }

    @Test
    void un_refus_de_politique_ou_de_preuve_n_emet_ni_ne_trace_rien() {
        EmettreCertificatIndividuel cas = cas(autorite);
        assertThatThrownBy(() -> cas.emettre(requete("cachet-organisation", new byte[] {1}, MAINTENANT))).isInstanceOf(ObjetInadmissible.class);
        assertThatThrownBy(() -> cas.emettre(requete("certificat-individuel", new byte[] {1}, MAINTENANT.minus(Duration.ofHours(1)))))
                .isInstanceOf(AttestationIrrecevable.class);
        assertThatThrownBy(() -> cas.emettre(requete("certificat-individuel", new byte[0], MAINTENANT)))
                .isInstanceOf(PreuveDePossession.DemandeIllisible.class);
        assertThat(emissions).isEmpty();
        assertThat(traces).isEmpty();
    }

    @Test
    void un_echec_de_l_ac_remonte_sans_trace() {
        IllegalStateException panne = new IllegalStateException("module indisponible");
        EmettreCertificatIndividuel cas = cas(objet -> {
            throw panne;
        });
        assertThatThrownBy(() -> cas.emettre(requete("certificat-individuel", new byte[] {1}, MAINTENANT))).isSameAs(panne);
        assertThat(traces).isEmpty();
    }
}
