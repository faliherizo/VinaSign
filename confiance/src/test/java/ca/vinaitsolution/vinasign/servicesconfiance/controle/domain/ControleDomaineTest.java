package ca.vinaitsolution.vinasign.servicesconfiance.controle.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-156 — double contrôle : rôle exigé, deux personnes distinctes, délai, une seule décision. */
class ControleDomaineTest {

    private static final Instant T = Instant.parse("2026-12-06T10:00:00Z");
    private static final Set<String> OFFICIER = Set.of("officier-securite");
    private static final NatureOperation DOUBLE = new NatureOperation("revocation-certificat", "officier-securite", 2, Duration.ofHours(24));
    private static final NatureOperation SIMPLE = new NatureOperation("suspension-certificat", "officier-securite", 1, Duration.ofHours(1));
    private static final Decideur ANA = new Decideur("ana");
    private static final Decideur BOB = new Decideur("bob");

    private static OperationSensible proposee(NatureOperation nature) {
        return OperationSensible.proposer(UUID.randomUUID(), nature, "certificat:signatures.1f", Map.of("numero", "1f"),
                new OperationSensible.Proposition(ANA, T), OFFICIER);
    }

    @Test
    void une_seconde_personne_du_role_approuve_avant_le_delai() {
        OperationSensible o = proposee(DOUBLE);
        assertThat(o.etat()).isEqualTo(EtatOperation.PROPOSEE);
        assertThat(o.decision()).isEmpty();
        assertThat(o.expireLe()).isEqualTo(T.plus(Duration.ofHours(24)));
        assertThat(o.reference()).isEqualTo("operation:" + o.id());
        OperationSensible approuvee = o.approuver(new OperationSensible.Decision(BOB, T.plusSeconds(60)), OFFICIER);
        assertThat(approuvee.etat()).isEqualTo(EtatOperation.APPROUVEE);
        assertThat(approuvee.decision()).contains(new OperationSensible.Decision(BOB, T.plusSeconds(60)));
        assertThat(approuvee.proposition()).isEqualTo(o.proposition());
        assertThat(approuvee.parametres()).isEqualTo(Map.of("numero", "1f"));
        assertThat(approuvee.objet()).isEqualTo("certificat:signatures.1f");
    }

    @Test
    void une_seule_personne_est_refusee_pour_une_operation_a_double_controle() {
        OperationSensible o = proposee(DOUBLE);
        assertThatThrownBy(() -> o.approuver(new OperationSensible.Decision(ANA, T.plusSeconds(1)), OFFICIER))
                .isInstanceOf(ControleRefuse.MemePersonne.class)
                .hasMessage("L'approbation exige une personne distincte de celle qui a proposé.");
        OperationSensible simple = proposee(SIMPLE);
        assertThat(simple.approuver(new OperationSensible.Decision(ANA, T), OFFICIER).etat())
                .as("nature à une personne : son proposeur l'approuve").isEqualTo(EtatOperation.APPROUVEE);
    }

    @Test
    void le_role_est_exige_pour_proposer_approuver_et_rejeter() {
        assertThatThrownBy(() -> OperationSensible.proposer(UUID.randomUUID(), DOUBLE, "x:y", Map.of(), new OperationSensible.Proposition(ANA, T),
                Set.of("auditeur"))).isInstanceOf(ControleRefuse.HabilitationInsuffisante.class)
                .hasMessage("Rôle « officier-securite » exigé pour cette opération.");
        OperationSensible o = proposee(DOUBLE);
        assertThatThrownBy(() -> o.approuver(new OperationSensible.Decision(BOB, T), Set.of("auditeur", "operateur-enregistrement")))
                .isInstanceOf(ControleRefuse.HabilitationInsuffisante.class);
        assertThatThrownBy(() -> o.rejeter(new OperationSensible.Decision(BOB, T), Set.of()))
                .isInstanceOf(ControleRefuse.HabilitationInsuffisante.class);
    }

    @Test
    void le_proposeur_peut_retirer_sa_proposition_et_une_operation_ne_se_decide_qu_une_fois() {
        OperationSensible rejetee = proposee(DOUBLE).rejeter(new OperationSensible.Decision(ANA, T.plusSeconds(5)), OFFICIER);
        assertThat(rejetee.etat()).isEqualTo(EtatOperation.REJETEE);
        assertThat(rejetee.decision()).contains(new OperationSensible.Decision(ANA, T.plusSeconds(5)));
        assertThatThrownBy(() -> rejetee.approuver(new OperationSensible.Decision(BOB, T.plusSeconds(6)), OFFICIER))
                .isInstanceOf(ControleRefuse.DejaDecidee.class).hasMessage("Opération déjà décidée.");
        OperationSensible approuvee = proposee(DOUBLE).approuver(new OperationSensible.Decision(BOB, T), OFFICIER);
        assertThatThrownBy(() -> approuvee.rejeter(new OperationSensible.Decision(BOB, T), OFFICIER)).isInstanceOf(ControleRefuse.DejaDecidee.class);
    }

    @Test
    void au_dela_du_delai_la_proposition_expire() {
        OperationSensible o = proposee(DOUBLE);
        Instant fin = T.plus(Duration.ofHours(24));
        assertThat(o.approuver(new OperationSensible.Decision(BOB, fin.minusMillis(1)), OFFICIER).etat()).isEqualTo(EtatOperation.APPROUVEE);
        assertThatThrownBy(() -> o.approuver(new OperationSensible.Decision(BOB, fin), OFFICIER))
                .isInstanceOf(ControleRefuse.Expiree.class).hasMessage("Délai d'approbation échu : proposer de nouveau.");
        assertThatThrownBy(() -> o.rejeter(new OperationSensible.Decision(BOB, fin.plusSeconds(1)), OFFICIER)).isInstanceOf(ControleRefuse.Expiree.class);
    }

    @Test
    void les_valeurs_sont_contraintes() {
        assertThat(new Decideur("a").reference()).isEqualTo("personnel:a");
        new Decideur("a".repeat(80));
        assertThatThrownBy(() -> new Decideur("a".repeat(81))).isInstanceOf(IllegalArgumentException.class).hasMessage("Identifiant de décideur invalide.");
        assertThatThrownBy(() -> new Decideur(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Decideur("Ana@exemple.ca")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NatureOperation(null, "r", 1, Duration.ofHours(1))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new NatureOperation("c", null, 1, Duration.ofHours(1))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new NatureOperation("c", "r", 0, Duration.ofHours(1))).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Une opération sensible requiert une ou deux personnes.");
        assertThatThrownBy(() -> new NatureOperation("c", "r", 3, Duration.ofHours(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NatureOperation("c", "r", 2, null)).isInstanceOf(IllegalArgumentException.class).hasMessage("Délai d'approbation invalide.");
        assertThatThrownBy(() -> new NatureOperation("c", "r", 2, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NatureOperation("c", "r", 2, Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThat(DOUBLE.exigeDoubleControle()).isTrue();
        assertThat(SIMPLE.exigeDoubleControle()).isFalse();
        assertThat(new NatureOperation("c", "r", 1, Duration.ofNanos(1)).delai()).isEqualTo(Duration.ofNanos(1));
        assertThat(EtatOperation.REJETEE.code()).isEqualTo("rejetee");
        assertThat(EtatOperation.PROPOSEE.code()).isEqualTo("proposee");
        assertThat(EtatOperation.APPROUVEE.code()).isEqualTo("approuvee");
    }

    @Test
    void une_operation_est_complete_et_ses_parametres_figes() {
        Map<String, String> parametres = new HashMap<>(Map.of("a", "1"));
        var p = new OperationSensible.Proposition(ANA, T);
        OperationSensible o = new OperationSensible(UUID.randomUUID(), DOUBLE, "x:y", parametres, p, EtatOperation.PROPOSEE, Optional.empty());
        parametres.put("b", "2");
        assertThat(o.parametres()).isEqualTo(Map.of("a", "1"));
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> new OperationSensible(null, DOUBLE, "x:y", Map.of(), p, EtatOperation.PROPOSEE, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible(id, null, "x:y", Map.of(), p, EtatOperation.PROPOSEE, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible(id, DOUBLE, null, Map.of(), p, EtatOperation.PROPOSEE, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible(id, DOUBLE, "x:y", Map.of(), null, EtatOperation.PROPOSEE, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible(id, DOUBLE, "x:y", Map.of(), p, null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible(id, DOUBLE, "x:y", Map.of(), p, EtatOperation.PROPOSEE, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible.Proposition(null, T)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible.Proposition(ANA, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible.Decision(null, T)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new OperationSensible.Decision(ANA, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void une_proposition_dont_le_delai_est_echu_est_expiree_une_decidee_jamais() {
        OperationSensible o = proposee(DOUBLE);
        Instant fin = T.plus(Duration.ofHours(24));
        assertThat(o.estExpiree(fin.minusMillis(1))).isFalse();
        assertThat(o.estExpiree(fin)).isTrue();
        OperationSensible rejetee = o.rejeter(new OperationSensible.Decision(BOB, T), OFFICIER);
        assertThat(rejetee.estExpiree(fin.plusSeconds(1))).isFalse();
    }

    @Test
    void un_etat_se_retrouve_par_son_code_et_un_code_inconnu_n_est_pas_recopie() {
        assertThat(EtatOperation.depuisCode("proposee")).isEqualTo(EtatOperation.PROPOSEE);
        assertThat(EtatOperation.depuisCode("approuvee")).isEqualTo(EtatOperation.APPROUVEE);
        assertThat(EtatOperation.depuisCode("rejetee")).isEqualTo(EtatOperation.REJETEE);
        assertThatThrownBy(() -> EtatOperation.depuisCode("<perdue>")).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("État d'opération inconnu.");
    }
}
