package ca.vinaitsolution.vinasign.servicesconfiance.controle.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.ExecuteurOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.JournalControle;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.OperationsSensibles;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.EtatOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.NatureOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import java.time.Clock;
import java.time.Duration;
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

/**
 * VS-156 — le double contrôle sur des doublures : exécution seulement après l'approbation d'une seconde personne,
 * effet immédiat d'une nature à une personne, annulation si l'exécution échoue, traces au journal.
 */
class ControleApplicationTest {

    private static final Instant T = Instant.parse("2026-12-06T10:00:00Z");
    private static final Decideur ANA = new Decideur("ana");
    private static final Decideur BOB = new Decideur("bob");
    private static final Decideur EVE = new Decideur("eve");

    final Map<UUID, OperationSensible> base = new HashMap<>();
    final List<String> traces = new ArrayList<>();
    final List<String> executions = new ArrayList<>();
    RuntimeException panne;

    final OperationsSensibles operations = new OperationsSensibles() {
        @Override
        public void enregistrer(OperationSensible o) {
            base.put(o.id(), o);
        }

        @Override
        public Optional<OperationSensible> trouver(UUID id) {
            return Optional.ofNullable(base.get(id));
        }

        @Override
        public void decider(OperationSensible d) {
            if (base.get(d.id()).etat() != EtatOperation.PROPOSEE) {
                throw new ControleRefuse.DejaDecidee();
            }
            base.put(d.id(), d);
        }

        @Override
        public List<OperationSensible> lister(Optional<EtatOperation> etat, Optional<String> nature, int limite) {
            traces.add("lister " + limite);
            return base.values().stream().filter(o -> etat.map(e -> e == o.etat()).orElse(true))
                    .filter(o -> nature.map(n -> n.equals(o.nature().code())).orElse(true))
                    .sorted(java.util.Comparator.comparing((OperationSensible o) -> o.proposition().le()).reversed()).toList();
        }

        @Override
        public void annuler(OperationSensible d) {
            OperationSensible o = base.get(d.id());
            base.put(d.id(), new OperationSensible(o.id(), o.nature(), o.objet(), o.parametres(), o.proposition(), EtatOperation.PROPOSEE, Optional.empty()));
            traces.add("annulee");
        }
    };

    final class Executeur implements ExecuteurOperation {
        final String nature;

        Executeur(String nature) {
            this.nature = nature;
        }

        @Override
        public String nature() {
            return nature;
        }

        @Override
        public String objet(Map<String, String> p) {
            return "certificat:" + p.get("numero");
        }

        @Override
        public void verifier(OperationSensible o) {
            if ("0".equals(o.parametres().get("numero"))) {
                throw new IllegalArgumentException("numéro nul");
            }
        }

        @Override
        public void executer(OperationSensible o) {
            if (panne != null) {
                throw panne;
            }
            executions.add(nature + ":" + o.objet());
        }
    }

    final JournalControle journal = new JournalControle() {
        @Override
        public void proposee(OperationSensible o) {
            traces.add("proposee:" + o.proposition().par().identifiant());
        }

        @Override
        public void decidee(OperationSensible o) {
            traces.add(o.etat().code() + ":" + o.decision().orElseThrow().par().identifiant());
        }
    };

    private ControlerOperation controle() {
        Map<String, NatureOperation> natures = Map.of(
                "revocation", new NatureOperation("revocation", "officier", 2, Duration.ofHours(24)),
                "suspension", new NatureOperation("suspension", "officier", 1, Duration.ofHours(1)),
                "orpheline", new NatureOperation("orpheline", "officier", 2, Duration.ofHours(1)));
        Map<Decideur, Set<String>> roles = Map.of(ANA, Set.of("officier"), BOB, Set.of("officier"), EVE, Set.of("auditeur"));
        return new ControlerOperation(operations, new ControlerOperation.Regles(c -> Optional.ofNullable(natures.get(c)), d -> roles.getOrDefault(d, Set.of())),
                List.of(new Executeur("revocation"), new Executeur("suspension")),
                new ControlerOperation.Traces(journal, () -> new UUID(0, base.size() + 1), Clock.fixed(T, ZoneOffset.UTC)));
    }

    private static ControlerOperation.Proposition proposition(String nature, String numero, Decideur par) {
        return new ControlerOperation.Proposition(nature, Map.of("numero", numero), par);
    }

    @Test
    void l_operation_n_est_executee_qu_apres_l_approbation_d_une_seconde_personne() {
        ControlerOperation c = controle();
        OperationSensible o = c.proposer(proposition("revocation", "1f", ANA));
        assertThat(o.etat()).isEqualTo(EtatOperation.PROPOSEE);
        assertThat(o.objet()).isEqualTo("certificat:1f");
        assertThat(o.proposition()).isEqualTo(new OperationSensible.Proposition(ANA, T));
        assertThat(executions).isEmpty();
        assertThat(base.get(o.id())).isEqualTo(o);

        assertThatThrownBy(() -> c.approuver(o.id(), ANA)).isInstanceOf(ControleRefuse.MemePersonne.class);
        assertThatThrownBy(() -> c.approuver(o.id(), EVE)).isInstanceOf(ControleRefuse.HabilitationInsuffisante.class);
        assertThat(executions).as("refus testé pour une seule personne").isEmpty();

        OperationSensible approuvee = c.approuver(o.id(), BOB);
        assertThat(approuvee.etat()).isEqualTo(EtatOperation.APPROUVEE);
        assertThat(base.get(o.id())).isEqualTo(approuvee);
        assertThat(executions).containsExactly("revocation:certificat:1f");
        assertThat(traces).containsExactly("proposee:ana", "approuvee:bob");
        assertThat(c.consulter(o.id())).isEqualTo(approuvee);
        assertThatThrownBy(() -> c.approuver(o.id(), BOB)).isInstanceOf(ControleRefuse.DejaDecidee.class);
    }

    @Test
    void une_nature_a_une_personne_est_executee_des_sa_proposition() {
        OperationSensible o = controle().proposer(proposition("suspension", "2a", ANA));
        assertThat(o.etat()).isEqualTo(EtatOperation.APPROUVEE);
        assertThat(o.decision()).contains(new OperationSensible.Decision(ANA, T));
        assertThat(base.get(o.id()).etat()).isEqualTo(EtatOperation.APPROUVEE);
        assertThat(executions).containsExactly("suspension:certificat:2a");
        assertThat(traces).containsExactly("proposee:ana", "approuvee:ana");
    }

    @Test
    void une_execution_en_echec_rend_l_operation_a_l_etat_propose_sans_la_consigner_approuvee() {
        ControlerOperation c = controle();
        OperationSensible o = c.proposer(proposition("revocation", "1f", ANA));
        panne = new IllegalStateException("registre injoignable");
        assertThatThrownBy(() -> c.approuver(o.id(), BOB)).isSameAs(panne);
        assertThat(base.get(o.id()).etat()).isEqualTo(EtatOperation.PROPOSEE);
        assertThat(traces).containsExactly("proposee:ana", "annulee");
        panne = null;
        assertThat(c.approuver(o.id(), BOB).etat()).as("reprise").isEqualTo(EtatOperation.APPROUVEE);
    }

    @Test
    void un_rejet_clot_l_operation_sans_execution() {
        ControlerOperation c = controle();
        OperationSensible o = c.proposer(proposition("revocation", "1f", ANA));
        OperationSensible rejetee = c.rejeter(o.id(), BOB);
        assertThat(rejetee.etat()).isEqualTo(EtatOperation.REJETEE);
        assertThat(base.get(o.id())).isEqualTo(rejetee);
        assertThat(executions).isEmpty();
        assertThat(traces).containsExactly("proposee:ana", "rejetee:bob");
    }

    @Test
    void nature_inconnue_sans_executeur_ou_parametres_inexecutables_ne_sont_pas_enregistres() {
        ControlerOperation c = controle();
        assertThatThrownBy(() -> c.proposer(proposition("inconnue", "1f", ANA))).isInstanceOf(NatureInconnue.class)
                .hasMessage("Nature d'opération inconnue ou inactive : « inconnue ».");
        assertThatThrownBy(() -> c.proposer(proposition("orpheline", "1f", ANA))).isInstanceOf(NatureInconnue.class)
                .hasMessage("Nature d'opération inconnue ou inactive : « orpheline ».");
        assertThatThrownBy(() -> c.proposer(proposition("revocation", "0", ANA))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> c.proposer(proposition("revocation", "1f", EVE))).isInstanceOf(ControleRefuse.HabilitationInsuffisante.class);
        assertThat(base).isEmpty();
        assertThat(traces).isEmpty();
        assertThatThrownBy(() -> c.approuver(UUID.randomUUID(), BOB)).isInstanceOf(OperationIntrouvable.class).hasMessage("Opération sensible introuvable.");
        assertThatThrownBy(() -> c.rejeter(UUID.randomUUID(), BOB)).isInstanceOf(OperationIntrouvable.class);
        assertThatThrownBy(() -> c.consulter(UUID.randomUUID())).isInstanceOf(OperationIntrouvable.class);
    }

    private OperationSensible enBase(int n, Duration age, EtatOperation etat) {
        NatureOperation revocation = new NatureOperation("revocation", "officier", 2, Duration.ofHours(24));
        Optional<OperationSensible.Decision> decision = etat == EtatOperation.PROPOSEE ? Optional.empty()
                : Optional.of(new OperationSensible.Decision(BOB, T.minus(age).plusSeconds(60)));
        OperationSensible o = new OperationSensible(new UUID(1, n), revocation, "certificat:" + n, Map.of("numero", "0" + n),
                new OperationSensible.Proposition(ANA, T.minus(age)), etat, decision);
        base.put(o.id(), o);
        return o;
    }

    @Test
    void la_liste_des_propositions_ouvertes_ecarte_les_expirees_mais_pas_les_autres_etats() {
        OperationSensible recente = enBase(1, Duration.ofHours(1), EtatOperation.PROPOSEE);
        OperationSensible expiree = enBase(2, Duration.ofHours(25), EtatOperation.PROPOSEE);
        OperationSensible ancienne = enBase(3, Duration.ofHours(48), EtatOperation.APPROUVEE);
        ControlerOperation c = controle();
        assertThat(c.lister(Optional.of("proposee"), Optional.of("revocation"))).containsExactly(recente);
        assertThat(c.lister(Optional.of("approuvee"), Optional.empty())).containsExactly(ancienne);
        assertThat(c.lister(Optional.empty(), Optional.empty())).containsExactly(recente, expiree, ancienne);
        assertThat(c.lister(Optional.of("proposee"), Optional.of("suspension"))).isEmpty();
        assertThat(traces).containsOnly("lister " + ControlerOperation.LISTE_MAXIMALE);
        assertThat(ControlerOperation.LISTE_MAXIMALE).isEqualTo(200);
        assertThatThrownBy(() -> c.lister(Optional.of("inventee"), Optional.empty())).isInstanceOf(IllegalArgumentException.class);
    }
}
