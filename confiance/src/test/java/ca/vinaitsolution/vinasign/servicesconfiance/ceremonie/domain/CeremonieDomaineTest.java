package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CeremonieDomaineTest {

    private static final Instant T = Instant.parse("2026-12-06T14:00:00Z");
    private static final EtapeScript VERIFIER = new EtapeScript("verifier-poste", "Vérifier le poste hors ligne", NatureEtape.MANUELLE,
            "maitre", Map.of());
    private static final EtapeScript RACINE = new EtapeScript("racine", "Créer la racine", NatureEtape.RACINE_AUTO_SIGNEE, "officier",
            Map.of("profil", "racine"));
    private static final ScriptCeremonie SCRIPT = new ScriptCeremonie("creation-racine", "1", "temoin", List.of(VERIFIER, RACINE));
    private static final List<Participant> PRESENTS = List.of(new Participant("m", "Maître ESSAI", Set.of("maitre")),
            new Participant("o", "Officier ESSAI", Set.of("officier", "temoin")), new Participant("t", "Témoin ESSAI", Set.of("temoin")));

    private static ProcesVerbal repetitionComplete() {
        Ceremonie c = Ceremonie.repetition(SCRIPT, PRESENTS, T);
        c.consigner("verifier-poste", "m", "t", "constat attesté", T.plusSeconds(1));
        c.consigner("racine", "o", "t", "sha256:ab", T.plusSeconds(2));
        return c.cloturer(T.plusSeconds(3));
    }

    @Test
    void codes_et_textes_sont_contraints_a_une_ligne_sans_separateur() {
        assertThat(Codes.code("a-1", "Code")).isEqualTo("a-1");
        assertThat(Codes.texte("  Libellé  ", "Texte")).isEqualTo("Libellé");
        assertThatThrownBy(() -> Codes.code(null, "Code")).isInstanceOf(CeremonieRefusee.class).hasMessage("Code invalide : minuscules, chiffres et tirets.");
        assertThatThrownBy(() -> Codes.code("A", "Code")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> Codes.code("a-", "Code")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> Codes.texte(null, "Texte")).hasMessage("Texte : une ligne de 1 à 200 caractères, sans « | ».");
        assertThatThrownBy(() -> Codes.texte("  ", "Texte")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> Codes.texte("a|b", "Texte")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> Codes.texte("a\nb", "Texte")).isInstanceOf(CeremonieRefusee.class);
        assertThatThrownBy(() -> Codes.texte("x".repeat(201), "Texte")).isInstanceOf(CeremonieRefusee.class);
        assertThat(Codes.texte("x".repeat(200), "Texte")).hasSize(200);
    }

    @Test
    void une_etape_rend_ses_parametres_et_refuse_un_parametre_absent_ou_vide() {
        var etape = new EtapeScript("e", "Étape", NatureEtape.MANUELLE, "r", Map.of("a", "1", "vide", " "));
        assertThat(etape.parametre("a")).isEqualTo("1");
        assertThatThrownBy(() -> etape.parametre("b")).hasMessage("Étape e : paramètre « b » absent.");
        assertThatThrownBy(() -> etape.parametre("vide")).hasMessage("Étape e : paramètre « vide » absent.");
        assertThatThrownBy(() -> new EtapeScript("e", "Étape", null, "r", Map.of())).hasMessageContaining("nature");
        assertThatThrownBy(() -> new EtapeScript("e", "Étape", NatureEtape.MANUELLE, "r", null)).hasMessageContaining("paramètres");
        assertThat(etape.parametres()).containsOnlyKeys("a", "vide");
    }

    @Test
    void un_participant_tient_au_moins_un_role_valide() {
        assertThat(PRESENTS.get(1).tient("temoin")).isTrue();
        assertThat(PRESENTS.get(0).tient("temoin")).isFalse();
        assertThatThrownBy(() -> new Participant("p", "Nom", Set.of())).hasMessage("Le participant p ne tient aucun rôle.");
        assertThatThrownBy(() -> new Participant("p", "Nom", Set.of("Rôle"))).hasMessageContaining("Rôle invalide");
    }

    @Test
    void un_script_a_des_etapes_aux_codes_distincts_que_le_temoin_n_execute_pas() {
        assertThat(SCRIPT.rolesRequis()).containsExactly("maitre", "officier", "temoin");
        assertThatThrownBy(() -> new ScriptCeremonie("s", "1", "temoin", List.of())).hasMessage("Un script compte au moins une étape.");
        assertThatThrownBy(() -> new ScriptCeremonie("s", "1", "temoin", List.of(VERIFIER, VERIFIER)))
                .hasMessage("Deux étapes du script portent le même code.");
        assertThatThrownBy(() -> new ScriptCeremonie("s", "1", "maitre", List.of(VERIFIER)))
                .hasMessage("Le témoin atteste ; il n'exécute aucune étape.");
    }

    @Test
    void l_empreinte_du_script_change_avec_le_moindre_parametre() {
        assertThat(SCRIPT.empreinte()).hasSize(64).isEqualTo(new ScriptCeremonie("creation-racine", "1", "temoin",
                List.of(VERIFIER, RACINE)).empreinte());
        var autre = new EtapeScript("racine", "Créer la racine", NatureEtape.RACINE_AUTO_SIGNEE, "officier", Map.of("profil", "autre"));
        assertThat(new ScriptCeremonie("creation-racine", "1", "temoin", List.of(VERIFIER, autre)).empreinte()).isNotEqualTo(SCRIPT.empreinte());
        assertThat(new ScriptCeremonie("creation-racine", "2", "temoin", List.of(VERIFIER, RACINE)).empreinte()).isNotEqualTo(SCRIPT.empreinte());
        assertThatThrownBy(() -> ScriptCeremonie.condenseur("SHA-999")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SHA-999");
    }

    @Test
    void la_cere_monie_ne_s_ouvre_que_si_chaque_role_est_tenu_par_des_participants_distincts() {
        assertThatThrownBy(() -> Ceremonie.repetition(SCRIPT, PRESENTS.subList(0, 1), T))
                .hasMessage("Rôle « officier » non tenu : la cérémonie ne peut s'ouvrir.");
        assertThatThrownBy(() -> Ceremonie.repetition(SCRIPT, List.of(PRESENTS.get(0), PRESENTS.get(0), PRESENTS.get(1)), T))
                .hasMessage("Deux participants portent le même identifiant.");
        assertThat(Ceremonie.repetition(SCRIPT, PRESENTS, T).mode()).isEqualTo(ModeCeremonie.REPETITION);
    }

    @Test
    void les_etapes_se_font_dans_l_ordre_par_leur_role_et_attestees_par_un_autre_temoin() {
        Ceremonie c = Ceremonie.repetition(SCRIPT, PRESENTS, T);
        assertThat(c.prochaine()).contains(VERIFIER);
        assertThatThrownBy(() -> c.consigner("racine", "o", "t", "x", T)).hasMessage("Étape attendue : verifier-poste.");
        assertThatThrownBy(() -> c.consigner("verifier-poste", "o", "t", "x", T)).hasMessage("« o » ne tient pas le rôle « maitre ».");
        assertThatThrownBy(() -> c.consigner("verifier-poste", "inconnu", "t", "x", T)).hasMessage("« inconnu » ne tient pas le rôle « maitre ».");
        assertThatThrownBy(() -> c.consigner("verifier-poste", "m", "m", "x", T)).hasMessage("« m » ne tient pas le rôle « temoin ».");
        assertThatThrownBy(() -> c.cloturer(T)).hasMessage("Étapes restantes : la cérémonie ne peut être close.");
        c.consigner("verifier-poste", "m", "t", "constat", T);
        assertThatThrownBy(() -> c.consigner("racine", "o", "o", "x", T)).hasMessage("Le témoin d'une étape n'en est pas l'exécutant.");
        c.consigner("racine", "o", "t", "sha256:ab", T);
        assertThat(c.prochaine()).isEmpty();
        assertThatThrownBy(() -> c.consigner("racine", "o", "t", "x", T)).hasMessage("Toutes les étapes sont faites.");
    }

    @Test
    void le_proces_verbal_porte_le_script_les_participants_et_chaque_etape_et_se_relit() {
        ProcesVerbal pv = repetitionComplete();
        assertThat(pv.texte()).startsWith("PROCES-VERBAL|creation-racine|1|" + SCRIPT.empreinte() + "|REPETITION|2026-12-06T14:00:00Z|"
                + "2026-12-06T14:00:03Z\nPARTICIPANT|m|Maître ESSAI|maitre\nPARTICIPANT|o|Officier ESSAI|officier,temoin\n")
                .endsWith("ETAPE|racine|o|t|2026-12-06T14:00:02Z|sha256:ab\n");
        assertThat(pv.empreinte()).hasSize(64);
        ProcesVerbal relu = ProcesVerbal.depuisTexte(pv.texte());
        assertThat(relu).isEqualTo(pv);
        assertThat(relu.empreinte()).isEqualTo(pv.empreinte());
        assertThatThrownBy(() -> new EtapeRealisee("e", "m", "t", "x", null)).hasMessageContaining("instant");
        assertThatThrownBy(() -> new ProcesVerbal("s", "1", "e", null, T, T, List.of(), List.of())).hasMessageContaining("mode");
        assertThatThrownBy(() -> new ProcesVerbal("s", "1", "e", ModeCeremonie.REPETITION, null, T, List.of(), List.of())).hasMessageContaining("début");
        assertThatThrownBy(() -> new ProcesVerbal("s", "1", "e", ModeCeremonie.REPETITION, T, null, List.of(), List.of())).hasMessageContaining("fin");
    }

    @Test
    void un_proces_verbal_mal_forme_est_illisible() {
        String texte = repetitionComplete().texte();
        for (String altere : List.of("X|" + texte, texte.replace("|REPETITION|", "|INCONNU|"), texte.replace("2026-12-06T14:00:03Z", "hier"),
                texte.replace("PARTICIPANT|m|Maître ESSAI|maitre", "PARTICIPANT|m|maitre"),
                texte.replace("ETAPE|racine|o|t|2026-12-06T14:00:02Z|sha256:ab", "ETAPE|racine|o|t|demain|sha256:ab"),
                texte.replace("ETAPE|racine", "AUTRE|racine"), texte.replace("PARTICIPANT|m|Maître ESSAI|maitre", "PARTICIPANT|m|Maître|maitre,maitre"))) {
            assertThatThrownBy(() -> ProcesVerbal.depuisTexte(altere)).isInstanceOf(CeremonieRefusee.class).hasMessage("Procès-verbal illisible.");
        }
    }

    @Test
    void la_production_exige_la_repetition_complete_du_meme_script() {
        ProcesVerbal repetition = repetitionComplete();
        Ceremonie production = Ceremonie.production(SCRIPT, PRESENTS, repetition, T);
        assertThat(production.mode()).isEqualTo(ModeCeremonie.PRODUCTION);
        String refus = "La production exige la répétition à blanc complète de ce même script.";
        ProcesVerbal deProduction = new ProcesVerbal(repetition.script(), repetition.version(), repetition.empreinteScript(),
                ModeCeremonie.PRODUCTION, T, T, repetition.participants(), repetition.etapes());
        assertThatThrownBy(() -> Ceremonie.production(SCRIPT, PRESENTS, deProduction, T)).hasMessage(refus);
        var autreScript = new ScriptCeremonie("creation-racine", "2", "temoin", List.of(VERIFIER, RACINE));
        assertThatThrownBy(() -> Ceremonie.production(autreScript, PRESENTS, repetition, T)).hasMessage(refus);
        ProcesVerbal incomplete = new ProcesVerbal(repetition.script(), repetition.version(), repetition.empreinteScript(),
                ModeCeremonie.REPETITION, T, T, repetition.participants(), repetition.etapes().subList(0, 1));
        assertThatThrownBy(() -> Ceremonie.production(SCRIPT, PRESENTS, incomplete, T)).hasMessage(refus);
    }
}
