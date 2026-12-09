package ca.vinaitsolution.vinasign.servicesconfiance.statut.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port.ProtocoleOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Fenetre;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Interrogation;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.PolitiqueOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.RefusOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

class RepondreOcspTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");

    private List<Interrogation> interrogations = List.of();
    private boolean illisible;
    private boolean moduleEnPanne;
    private final List<String> traces = new ArrayList<>();

    private final ProtocoleOcsp protocole = new ProtocoleOcsp() {
        @Override
        public List<Interrogation> lire(byte[] demande) {
            if (illisible) {
                throw new DemandeIllisible(new IllegalArgumentException("ASN.1"));
            }
            return interrogations;
        }

        @Override
        public byte[] repondre(byte[] demande, String autorite, List<Statut> statuts, Fenetre fenetre) {
            if (moduleEnPanne) {
                throw new ReponseImpossible(new IllegalStateException("module"));
            }
            traces.add(autorite + " " + statuts + " " + fenetre);
            return new byte[] { 0 };
        }

        @Override
        public byte[] refuser(RefusOcsp motif) {
            return new byte[] { (byte) (motif.ordinal() + 1) };
        }
    };

    private final RepondreOcsp repondre = new RepondreOcsp(new PolitiqueOcsp(Duration.ofHours(1), 5), protocole,
            (autorite, numero) -> numero.equals(BigInteger.ONE) ? new Statut.Bon()
                    : numero.equals(BigInteger.TWO) ? new Statut.Revoque(T0, 1) : new Statut.Inconnu(),
            Clock.fixed(T0, ZoneOffset.UTC));

    private static Interrogation question(long numero) {
        return new Interrogation(Optional.of("signatures"), BigInteger.valueOf(numero));
    }

    @Test
    void chaque_question_recoit_son_statut_dans_l_ordre_sur_la_fenetre_de_la_politique() {
        interrogations = List.of(question(1), question(2), question(3));
        assertThat(repondre.repondre(new byte[] { 9 })).containsExactly(0);
        assertThat(traces).containsExactly("signatures " + List.of(new Statut.Bon(), new Statut.Revoque(T0, 1),
                new Statut.Inconnu()) + " " + new Fenetre(T0, T0.plus(Duration.ofHours(1))));
    }

    @Test
    void une_demande_illisible_recoit_le_refus_malformee() {
        illisible = true;
        assertThat(repondre.repondre(new byte[] { 9 })).containsExactly(RefusOcsp.DEMANDE_MALFORMEE.ordinal() + 1);
    }

    @Test
    void une_ac_non_servie_recoit_le_refus_non_autorisee_sans_lecture_du_registre() {
        interrogations = List.of(new Interrogation(Optional.empty(), BigInteger.ONE));
        assertThat(repondre.repondre(new byte[] { 9 })).containsExactly(RefusOcsp.NON_AUTORISEE.ordinal() + 1);
        assertThat(traces).isEmpty();
    }

    @Test
    void un_module_hors_service_donne_l_erreur_interne_du_protocole() {
        interrogations = List.of(question(1));
        moduleEnPanne = true;
        assertThat(repondre.repondre(new byte[] { 9 })).containsExactly(RefusOcsp.ERREUR_INTERNE.ordinal() + 1);
    }
}
