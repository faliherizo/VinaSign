package ca.vinaitsolution.vinasign.enveloppe.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.enveloppe.application.port.ConservationEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.application.port.SuppressionDocuments;
import ca.vinaitsolution.vinasign.enveloppe.domain.EvenementEnveloppe;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PseudonymiserEnveloppesTest {

    private static final Instant MAINTENANT = Instant.parse("2037-01-01T00:00:00Z");
    private static final Duration NOUVEL_ESSAI = Duration.ofHours(6);

    private final Base base = new Base();
    private final Stockage stockage = new Stockage();
    private final PseudonymiserEnveloppes cas = new PseudonymiserEnveloppes(base, stockage, UUID::randomUUID,
            Clock.fixed(MAINTENANT, ZoneOffset.UTC), new PseudonymiserEnveloppes.Reglages(10, NOUVEL_ESSAI));

    @Test
    void chaque_enveloppe_echue_est_pseudonymisee_par_la_plateforme_et_consignee() {
        UUID enveloppe = UUID.randomUUID();
        UUID organisation = UUID.randomUUID();
        base.echues.add(new ConservationEnveloppes.EnveloppeEchue(enveloppe, organisation));

        assertThat(cas.executer().pseudonymisees()).isEqualTo(1);

        EvenementEnveloppe ev = base.evenements.getFirst();
        assertThat(ev.enveloppe().valeur()).isEqualTo(enveloppe);
        assertThat(ev.organisation().valeur()).isEqualTo(organisation);
        assertThat(ev.type()).isEqualTo("enveloppe-pseudonymisee");
        assertThat(ev.acteur()).isEqualTo("plateforme:conservation");
        assertThat(ev.survenuLe()).isEqualTo(MAINTENANT);
        assertThat(ev.donnees()).isEmpty();
    }

    @Test
    void une_enveloppe_deja_traitee_ailleurs_n_est_pas_comptee() {
        base.echues.add(new ConservationEnveloppes.EnveloppeEchue(UUID.randomUUID(), UUID.randomUUID()));
        base.accepte = false;
        assertThat(cas.executer().pseudonymisees()).isZero();
    }

    @Test
    void les_objets_dus_sont_supprimes_et_un_objet_verrouille_est_retente_plus_tard() {
        base.dus.addAll(List.of("libre", "verrouille", "autre"));
        stockage.verrouilles.add("verrouille");

        PseudonymiserEnveloppes.Bilan bilan = cas.executer();

        assertThat(bilan.objetsSupprimes()).isEqualTo(2);
        assertThat(stockage.supprimes).containsExactly("libre", "autre");
        assertThat(base.supprimes).containsExactly("libre", "autre");
        assertThat(base.reportes).containsExactly(Map.entry("verrouille", MAINTENANT.plus(NOUVEL_ESSAI)));
    }

    @Test
    void la_taille_du_lot_borne_les_deux_lectures() {
        cas.executer();
        assertThat(base.limites).containsExactly(10, 10);
    }

    @Test
    void des_reglages_nuls_ou_negatifs_sont_refuses() {
        assertThatThrownBy(() -> new PseudonymiserEnveloppes.Reglages(0, NOUVEL_ESSAI)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PseudonymiserEnveloppes.Reglages(1, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PseudonymiserEnveloppes.Reglages(1, Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new PseudonymiserEnveloppes.Reglages(1, Duration.ofSeconds(1)).lot()).isEqualTo(1);
    }

    private static final class Base implements ConservationEnveloppes {
        final List<EnveloppeEchue> echues = new ArrayList<>();
        final List<EvenementEnveloppe> evenements = new ArrayList<>();
        final List<String> dus = new ArrayList<>();
        final List<String> supprimes = new ArrayList<>();
        final Map<String, Instant> reportes = new LinkedHashMap<>();
        final List<Integer> limites = new ArrayList<>();
        boolean accepte = true;

        @Override
        public List<EnveloppeEchue> echues(Instant maintenant, int limite) {
            limites.add(limite);
            return echues;
        }

        @Override
        public boolean pseudonymiser(EvenementEnveloppe evenement) {
            evenements.add(evenement);
            return accepte;
        }

        @Override
        public List<String> objetsDus(Instant maintenant, int limite) {
            limites.add(limite);
            return dus;
        }

        @Override
        public void objetSupprime(String cle) {
            supprimes.add(cle);
        }

        @Override
        public void reporter(String cle, Instant prochainEssai) {
            reportes.put(cle, prochainEssai);
        }
    }

    private static final class Stockage implements SuppressionDocuments {
        final Set<String> verrouilles = new java.util.HashSet<>();
        final List<String> supprimes = new ArrayList<>();

        @Override
        public void supprimer(String cle) {
            if (verrouilles.contains(cle)) {
                throw new ObjetVerrouille(cle, null);
            }
            supprimes.add(cle);
        }
    }
}
