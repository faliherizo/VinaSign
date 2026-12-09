package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class JournalDomaineTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00.123456789Z");
    private static final Reference SYSTEME = new Reference("systeme");
    private static final Reference CERTIFICAT = new Reference("certificat:0a1b2c");

    private static List<Entree> journal(int taille) {
        List<Entree> entrees = new ArrayList<>();
        Entree precedente = null;
        for (int i = 0; i < taille; i++) {
            precedente = Entree.suivante(precedente, T0.plusSeconds(i), new CodeOperation("certificat-emis"), SYSTEME, CERTIFICAT,
                    new Details(Map.of("profil", "cachet", "rang", Integer.toString(i))));
            entrees.add(precedente);
        }
        return entrees;
    }

    private static Entree avecInstant(Entree e, Instant instant) {
        return new Entree(e.rang(), instant, e.operation(), e.acteur(), e.objet(), e.details(), e.precedente(), e.empreinte());
    }

    @Test
    void la_premiere_entree_part_de_l_origine_et_l_instant_est_tronque_a_la_microseconde() {
        Entree e = journal(1).get(0);
        assertThat(e.rang()).isEqualTo(1);
        assertThat(e.precedente()).isEqualTo(Empreinte.ORIGINE);
        assertThat(e.instant()).isEqualTo(Instant.parse("2026-12-05T10:00:00.123456Z"));
        assertThat(e.estScellee()).isTrue();
        assertThat(new Entree(1, T0, e.operation(), SYSTEME, CERTIFICAT, e.details(), e.precedente(), e.empreinte()).instant())
                .isEqualTo(e.instant());
    }

    @Test
    void l_empreinte_couvre_la_forme_canonique_attendue() {
        Entree e = Entree.suivante(null, Instant.EPOCH.plusNanos(2_000), new CodeOperation("revocation-confirmee"),
                new Reference("personnel:3f2a"), CERTIFICAT, new Details(Map.of("motif", "cle-compromise", "a", "1")));
        String attendu = "1|2|revocation-confirmee|personnel:3f2a|certificat:0a1b2c|a=1;motif=cle-compromise|" + "0".repeat(64);
        assertThat(e.empreinte()).isEqualTo(Empreinte.calculer(attendu));
    }

    @Test
    void un_journal_intact_est_integre_et_sa_tete_est_la_derniere_empreinte() {
        List<Entree> entrees = journal(3);
        VerificationChaine v = VerificationChaine.complet(entrees);
        assertThat(v).isEqualTo(new VerificationChaine(true, 3, OptionalLong.empty(), entrees.get(2).empreinte(), 4));
        assertThat(entrees.get(1).precedente()).isEqualTo(entrees.get(0).empreinte());
        assertThat(entrees.get(2).rang()).isEqualTo(3);
    }

    @Test
    void un_journal_vide_est_integre_a_l_origine() {
        assertThat(VerificationChaine.complet(List.of()))
                .isEqualTo(new VerificationChaine(true, 0, OptionalLong.empty(), Empreinte.ORIGINE, 1));
        assertThat(VerificationChaine.extrait(List.of()).tete()).isEqualTo(Empreinte.ORIGINE);
    }

    @Test
    void une_entree_modifiee_rompt_la_chaine_a_son_rang() {
        List<Entree> entrees = new ArrayList<>(journal(3));
        entrees.set(1, avecInstant(entrees.get(1), entrees.get(1).instant().plusSeconds(1)));
        assertThat(entrees.get(1).estScellee()).isFalse();
        VerificationChaine v = VerificationChaine.complet(entrees);
        assertThat(v.integre()).isFalse();
        assertThat(v.rupture()).hasValue(2);
        assertThat(v.tete()).isEqualTo(entrees.get(0).empreinte());
    }

    @Test
    void une_entree_retiree_rompt_la_chaine() {
        List<Entree> entrees = new ArrayList<>(journal(3));
        entrees.remove(1);
        assertThat(VerificationChaine.complet(entrees).rupture()).hasValue(2);
    }

    @Test
    void une_entree_rescellee_hors_de_la_chaine_est_detectee_par_le_lien() {
        List<Entree> entrees = new ArrayList<>(journal(3));
        Entree faussaire = Entree.suivante(null, T0, new CodeOperation("certificat-emis"), SYSTEME, CERTIFICAT, Details.AUCUN);
        Entree deuxieme = Entree.suivante(faussaire, T0, new CodeOperation("certificat-emis"), SYSTEME, CERTIFICAT, Details.AUCUN);
        entrees.set(1, deuxieme);
        assertThat(deuxieme.estScellee()).isTrue();
        assertThat(VerificationChaine.complet(entrees).rupture()).hasValue(2);
    }

    @Test
    void un_journal_complet_doit_commencer_au_rang_un_a_l_origine() {
        List<Entree> entrees = journal(3);
        assertThat(VerificationChaine.complet(entrees.subList(1, 3)))
                .isEqualTo(new VerificationChaine(false, 2, OptionalLong.of(1), Empreinte.ORIGINE, 1));
        Entree premiere = entrees.get(0);
        Entree mauvaiseOrigine = new Entree(1, premiere.instant(), premiere.operation(), SYSTEME, CERTIFICAT, premiere.details(),
                entrees.get(1).empreinte(), premiere.empreinte());
        assertThat(VerificationChaine.complet(List.of(mauvaiseOrigine)).rupture()).hasValue(1);
    }

    @Test
    void un_extrait_se_verifie_depuis_l_empreinte_que_declare_sa_premiere_entree() {
        List<Entree> entrees = journal(4);
        VerificationChaine v = VerificationChaine.extrait(entrees.subList(2, 4));
        assertThat(v).isEqualTo(new VerificationChaine(true, 2, OptionalLong.empty(), entrees.get(3).empreinte(), 5));
    }

    @Test
    void les_references_refusent_ce_qui_ressemble_a_une_donnee_personnelle_sans_la_recopier() {
        assertThat(new Reference("client:plateforme.vinasign").valeur()).isEqualTo("client:plateforme.vinasign");
        assertThatThrownBy(() -> new Reference("personnel:jean.dupont@clinique.ca"))
                .isInstanceOf(Reference.ReferenceInvalide.class)
                .hasMessageNotContaining("dupont").hasMessageContaining("33 caractères");
        assertThatThrownBy(() -> new Reference("Jean Dupont")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Reference("client:" + "a".repeat(81))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Reference("client:" + "a".repeat(80)).valeur()).hasSize(87);
        assertThatThrownBy(() -> new Reference(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void les_codes_d_operation_sont_des_codes_de_referentiel() {
        assertThat(new CodeOperation("certificat-emis").valeur()).isEqualTo("certificat-emis");
        assertThatThrownBy(() -> new CodeOperation("Certificat émis")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CodeOperation("a")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CodeOperation("a" + "b".repeat(60))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new CodeOperation("a" + "b".repeat(59)).valeur()).hasSize(60);
        assertThatThrownBy(() -> new CodeOperation(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void les_details_sont_tries_immuables_et_contraints() {
        Map<String, String> source = new HashMap<>(Map.of("zeta", "2", "alpha", "1"));
        Details d = new Details(source);
        source.put("beta", "3");
        assertThat(d.canonique()).isEqualTo("alpha=1;zeta=2");
        assertThat(d.valeur("zeta")).isEqualTo("2");
        assertThat(Details.AUCUN.canonique()).isEmpty();
        assertThatThrownBy(() -> d.attributs().put("x", "y")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> new Details(Map.of("courriel", "a@b.ca"))).hasMessageNotContaining("a@b.ca");
        assertThatThrownBy(() -> new Details(Map.of("motif", "a;b=c"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Details(Map.of("Motif", "x"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Details(Map.of("motif", "x".repeat(201)))).isInstanceOf(IllegalArgumentException.class);
        Map<String, String> nul = new HashMap<>();
        nul.put("motif", null);
        assertThatThrownBy(() -> new Details(nul)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Details((Map<String, String>) null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void une_entree_exige_tous_ses_champs_et_un_rang_positif() {
        Entree e = journal(1).get(0);
        assertThatThrownBy(() -> new Entree(0, T0, e.operation(), SYSTEME, CERTIFICAT, e.details(), e.precedente(), e.empreinte()))
                .hasMessageContaining("rang");
        assertThatThrownBy(() -> new Entree(1, null, e.operation(), SYSTEME, CERTIFICAT, e.details(), e.precedente(), e.empreinte()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Entree(1, T0, null, SYSTEME, CERTIFICAT, e.details(), e.precedente(), e.empreinte()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Entree(1, T0, e.operation(), null, CERTIFICAT, e.details(), e.precedente(), e.empreinte()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Entree(1, T0, e.operation(), SYSTEME, null, e.details(), e.precedente(), e.empreinte()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Entree(1, T0, e.operation(), SYSTEME, CERTIFICAT, null, e.precedente(), e.empreinte()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Entree(1, T0, e.operation(), SYSTEME, CERTIFICAT, e.details(), null, e.empreinte()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Entree(1, T0, e.operation(), SYSTEME, CERTIFICAT, e.details(), e.precedente(), null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void une_empreinte_est_un_sha256_hexadecimal_minuscule() {
        assertThat(Empreinte.calculer("abc").hex())
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThatThrownBy(() -> new Empreinte("BA" + "0".repeat(62))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Empreinte("0".repeat(63))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Empreinte(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Empreinte.condenseur("SHA-inexistant")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SHA-inexistant");
    }

    @Test
    void une_verification_se_poursuit_page_par_page_et_une_chaine_rompue_le_reste() {
        List<Entree> entrees = journal(4);
        VerificationChaine v = VerificationChaine.complet(entrees.subList(0, 2)).poursuivre(entrees.subList(2, 4));
        assertThat(v).isEqualTo(VerificationChaine.complet(entrees));
        VerificationChaine rompue = VerificationChaine.complet(entrees.subList(1, 2));
        assertThat(rompue.poursuivre(entrees.subList(2, 4))).isSameAs(rompue);
        assertThat(VerificationChaine.complet(entrees.subList(0, 1)).poursuivre(entrees.subList(2, 4)).rupture()).hasValue(2);
    }

    @Test
    void les_details_se_relisent_depuis_leur_forme_canonique() {
        Details d = new Details(Map.of("motif", "", "profil", "cachet"));
        assertThat(Details.depuisCanonique(d.canonique())).isEqualTo(d);
        assertThat(Details.depuisCanonique("")).isSameAs(Details.AUCUN);
        assertThatThrownBy(() -> Details.depuisCanonique("motif")).hasMessageContaining("canonique");
    }
}
