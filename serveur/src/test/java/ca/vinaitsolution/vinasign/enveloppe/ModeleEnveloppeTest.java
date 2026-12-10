package ca.vinaitsolution.vinasign.enveloppe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.enveloppe.domain.ChampModele;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleIntrouvable;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleModifie;
import ca.vinaitsolution.vinasign.enveloppe.domain.RoleModele;
import ca.vinaitsolution.vinasign.enveloppe.domain.SaisieInvalide;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** VS-062 : un modèle valide ses rôles et ses champs ; une révision donne la version suivante sans toucher à la première. */
class ModeleEnveloppeTest {

    private static final UUID ID = UUID.randomUUID();
    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.randomUUID());
    private static final Instant T0 = Instant.parse("2026-12-09T12:00:00Z");
    private static final RoleModele EMPLOYE = new RoleModele(" employe ", 1, "invite", " ");
    private static final ChampModele SIGNATURE = new ChampModele("employe", "signature", " Signature ", 1, 0.1, 0.1, 0.3, 0.1, true);

    private static ModeleEnveloppe modele(List<RoleModele> roles, List<ChampModele> champs) {
        return ModeleEnveloppe.creer(ID, ORG, " Contrat ", "document", roles, champs, T0);
    }

    @Test
    void un_modele_nait_en_version_1_epure() {
        ModeleEnveloppe m = modele(List.of(EMPLOYE), List.of(SIGNATURE));
        assertThat(m.version()).isEqualTo(1);
        assertThat(m.nom()).isEqualTo("Contrat");
        assertThat(m.roles()).singleElement().satisfies(r -> {
            assertThat(r.code()).isEqualTo("employe");
            assertThat(r.niveau()).isNull();
        });
        assertThat(m.champs().getFirst().libelle()).isEqualTo("Signature");
        assertThat(new RoleModele("x", 100, "invite", " fort ").niveau()).isEqualTo("fort");
        assertThat(new RoleModele("x", 1, "invite", null).niveau()).isNull();
        assertThat(ModeleEnveloppe.creer(ID, ORG, "Sans champ", "document", List.of(EMPLOYE), null, T0).champs()).isEmpty();
    }

    @Test
    void reviser_donne_la_version_suivante_et_laisse_la_precedente_intacte() {
        ModeleEnveloppe v1 = modele(List.of(EMPLOYE), List.of(SIGNATURE));
        RoleModele gestionnaire = new RoleModele("gestionnaire", 2, "invite", null);
        ModeleEnveloppe v2 = v1.reviser("Contrat 2", "empreinte", List.of(EMPLOYE, gestionnaire), List.of(), T0.plusSeconds(60));
        assertThat(v2.version()).isEqualTo(2);
        assertThat(v2.id()).isEqualTo(ID);
        assertThat(v2.organisation()).isEqualTo(ORG);
        assertThat(v2.mode()).isEqualTo("empreinte");
        assertThat(v2.roles()).hasSize(2);
        assertThat(v2.creeLe()).isEqualTo(T0.plusSeconds(60));
        assertThat(v1.version()).isEqualTo(1);
        assertThat(v1.roles()).hasSize(1);
    }

    @Test
    void le_champ_d_un_modele_se_place_pour_le_signataire_du_role() {
        UUID id = UUID.randomUUID();
        UUID signataire = UUID.randomUUID();
        var champ = SIGNATURE.pour(id, signataire);
        assertThat(champ.id()).isEqualTo(id);
        assertThat(champ.signataire()).isEqualTo(signataire);
        assertThat(champ.type()).isEqualTo("signature");
        assertThat(champ.libelle()).isEqualTo("Signature");
        assertThat(List.of(champ.page(), champ.x(), champ.y(), champ.largeur(), champ.hauteur())).containsExactly(1, 0.1, 0.1, 0.3, 0.1);
        assertThat(champ.obligatoire()).isTrue();
    }

    @Test
    void un_modele_incomplet_est_refuse() {
        assertThatThrownBy(() -> new ModeleEnveloppe(null, ORG, 1, "n", "document", List.of(EMPLOYE), List.of(), T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ModeleEnveloppe(ID, null, 1, "n", "document", List.of(EMPLOYE), List.of(), T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ModeleEnveloppe(ID, ORG, 1, "n", "document", List.of(EMPLOYE), List.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ModeleEnveloppe(ID, ORG, 0, "n", "document", List.of(EMPLOYE), List.of(), T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nom_mode_et_textes_sont_bornes() {
        motif(() -> ModeleEnveloppe.creer(ID, ORG, " ", "document", List.of(EMPLOYE), List.of(), T0), "modele-invalide");
        motif(() -> ModeleEnveloppe.creer(ID, ORG, null, "document", List.of(EMPLOYE), List.of(), T0), "modele-invalide");
        motif(() -> ModeleEnveloppe.creer(ID, ORG, "x".repeat(201), "document", List.of(EMPLOYE), List.of(), T0), "modele-invalide");
        assertThat(ModeleEnveloppe.creer(ID, ORG, "x".repeat(200), "document", List.of(EMPLOYE), List.of(), T0).nom()).hasSize(200);
        motif(() -> ModeleEnveloppe.creer(ID, ORG, "n", "", List.of(EMPLOYE), List.of(), T0), "modele-invalide");
        motif(() -> new RoleModele("", 1, "invite", null), "modele-invalide");
        motif(() -> new RoleModele("r", 1, " ", null), "modele-invalide");
        motif(() -> new ChampModele("employe", "signature", "x".repeat(121), 1, 0, 0, 0.1, 0.1, false), "modele-invalide");
    }

    @Test
    void l_ordre_d_un_role_va_de_1_a_100() {
        motif(() -> new RoleModele("r", 0, "invite", null), "modele-invalide");
        motif(() -> new RoleModele("r", 101, "invite", null), "modele-invalide");
    }

    @Test
    void les_roles_sont_de_1_a_50_chacun_une_seule_fois() {
        motif(() -> modele(List.of(), List.of()), "modele-invalide");
        motif(() -> modele(null, List.of()), "modele-invalide");
        motif(() -> modele(List.of(EMPLOYE, new RoleModele("employe", 2, "invite", null)), List.of()), "modele-invalide");
        List<RoleModele> cinquante = IntStream.rangeClosed(1, 50).mapToObj(i -> new RoleModele("r" + i, i, "invite", null)).toList();
        assertThat(modele(cinquante, List.of()).roles()).hasSize(50);
        List<RoleModele> trop = IntStream.rangeClosed(1, 51).mapToObj(i -> new RoleModele("r" + i, 1, "invite", null)).toList();
        motif(() -> modele(trop, List.of()), "modele-invalide");
    }

    @Test
    void un_champ_tient_dans_la_page_et_vise_un_role_du_modele() {
        motif(() -> new ChampModele("employe", "signature", "s", 0, 0, 0, 0.1, 0.1, true), "modele-invalide");
        motif(() -> new ChampModele("employe", "signature", "s", 1, 0.95, 0, 0.1, 0.1, true), "modele-invalide");
        motif(() -> new ChampModele("employe", "signature", "s", 1, 0, 0.95, 0.1, 0.1, true), "modele-invalide");
        motif(() -> modele(List.of(EMPLOYE), List.of(new ChampModele("temoin", "signature", "s", 1, 0, 0, 0.1, 0.1, true))), "role-inconnu");
    }

    @Test
    void au_plus_500_champs() {
        assertThat(modele(List.of(EMPLOYE), Collections.nCopies(500, SIGNATURE)).champs()).hasSize(500);
        motif(() -> modele(List.of(EMPLOYE), Collections.nCopies(501, SIGNATURE)), "modele-invalide");
    }

    @Test
    void les_erreurs_du_modele_disent_leur_nature() {
        assertThat(new ModeleIntrouvable().type()).isEqualTo("modele-introuvable");
        assertThat(new ModeleIntrouvable().nature()).isEqualTo(ModeleIntrouvable.Nature.INTROUVABLE);
        assertThat(new ModeleModifie().type()).isEqualTo("modele-modifie");
        assertThat(new ModeleModifie().nature()).isEqualTo(ModeleModifie.Nature.CONFLIT);
    }

    private static void motif(Runnable action, String type) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(SaisieInvalide.class, e -> assertThat(e.type()).isEqualTo(type));
    }
}
