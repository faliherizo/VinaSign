package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/** VS-155 : ancrage sans doublon, sceau de l'export, verdict sur un export déposé. */
class AncrageDomaineTest {

    private static final Instant T = Instant.parse("2027-03-10T10:00:00Z");
    private static final JetonHorodatage JETON = new JetonHorodatage(new byte[] {1, 2, 3}, T);

    private static List<Entree> chaine(int nombre) {
        List<Entree> entrees = new ArrayList<>();
        Entree precedente = null;
        for (int i = 0; i < nombre; i++) {
            precedente = Entree.suivante(precedente, T, new CodeOperation("certificat-emis"), new Reference("systeme"),
                    new Reference("certificat:0" + i), Details.AUCUN);
            entrees.add(precedente);
        }
        return entrees;
    }

    private static Entree consignation(Entree tete, long rangAncre) {
        return Entree.suivante(tete, T, Ancrage.OPERATION, new Reference("systeme"), new Reference("journal:confiance"),
                new Details(Map.of("rang", Long.toString(rangAncre))));
    }

    @Test
    void un_journal_vide_n_est_pas_ancre_et_un_premier_ancrage_est_toujours_necessaire() {
        Entree tete = chaine(1).get(0);
        assertThat(Ancrage.necessaire(Optional.empty(), Optional.empty())).isFalse();
        assertThat(Ancrage.necessaire(Optional.of(tete), Optional.empty())).isTrue();
    }

    @Test
    void la_tete_deja_ancree_ou_sa_seule_consignation_ne_redemandent_pas_d_ancrage() {
        List<Entree> c = chaine(2);
        Ancrage ancrage = new Ancrage(2, c.get(1).empreinte(), JETON);
        assertThat(Ancrage.necessaire(Optional.of(c.get(1)), Optional.of(ancrage))).isFalse();
        Entree consigne = consignation(c.get(1), 2);
        assertThat(Ancrage.necessaire(Optional.of(consigne), Optional.of(ancrage))).isFalse();
    }

    @Test
    void la_tete_qui_a_bouge_redemande_un_ancrage() {
        List<Entree> c = chaine(3);
        Ancrage ancrage = new Ancrage(2, c.get(1).empreinte(), JETON);
        assertThat(Ancrage.necessaire(Optional.of(c.get(2)), Optional.of(ancrage))).as("autre opération au rang suivant").isTrue();
        Entree autreConsignation = consignation(c.get(1), 1);
        assertThat(Ancrage.necessaire(Optional.of(autreConsignation), Optional.of(ancrage))).as("consignation d'un autre rang").isTrue();
        Entree loin = consignation(consignation(c.get(1), 2), 2);
        assertThat(Ancrage.necessaire(Optional.of(loin), Optional.of(ancrage))).as("deux rangs plus loin").isTrue();
        Ancrage ancien = new Ancrage(1, c.get(0).empreinte(), JETON);
        assertThat(Ancrage.necessaire(Optional.of(consignation(c.get(1), 1)), Optional.of(ancien)))
                .as("consignation qui n'est pas au rang suivant de l'ancrage").isTrue();
    }

    @Test
    void l_ancrage_consigne_son_rang_sa_tete_et_l_instant_du_jeton_jamais_le_jeton() {
        Empreinte tete = Empreinte.calculer("tete");
        Ancrage a = new Ancrage(7, tete, JETON);
        assertThat(a.details().attributs()).containsExactlyInAnyOrderEntriesOf(Map.of("rang", "7", "tete", tete.hex(), "instant", T.toString()));
        assertThat(Ancrage.CODE).isEqualTo(Ancrage.OPERATION.valeur()).isEqualTo("journal-ancre");
        assertThatThrownBy(() -> new Ancrage(0, tete, JETON)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Ancrage(1, null, JETON)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Ancrage(1, tete, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_jeton_est_une_copie_defensive_comparee_par_contenu_et_jamais_affichee() {
        byte[] octets = {9, 8};
        JetonHorodatage j = new JetonHorodatage(octets, T);
        octets[0] = 0;
        assertThat(j.der()).containsExactly(9, 8);
        j.der()[0] = 0;
        assertThat(j.der()).containsExactly(9, 8);
        assertThat(j).isEqualTo(new JetonHorodatage(new byte[] {9, 8}, T)).hasSameHashCodeAs(new JetonHorodatage(new byte[] {9, 8}, T))
                .isNotEqualTo(new JetonHorodatage(new byte[] {9, 7}, T)).isNotEqualTo(new JetonHorodatage(new byte[] {9, 8}, T.plusSeconds(1)))
                .isNotEqualTo("jeton");
        assertThat(j.hashCode()).isNotEqualTo(new JetonHorodatage(new byte[] {9, 7}, T).hashCode()).isNotZero();
        assertThat(j.toString()).isEqualTo("JetonHorodatage[2 octets, " + T + "]");
        assertThatThrownBy(() -> new JetonHorodatage(new byte[0], T)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JetonHorodatage(null, T)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new JetonHorodatage(octets, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void l_ancrage_recu_est_une_copie_defensive_comparee_par_contenu() {
        Empreinte tete = Empreinte.calculer("t");
        byte[] octets = {4};
        AncrageRecu a = new AncrageRecu(3, tete, octets);
        octets[0] = 0;
        a.jeton()[0] = 0;
        assertThat(a.jeton()).containsExactly(4);
        assertThat(a).isEqualTo(new AncrageRecu(3, tete, new byte[] {4})).hasSameHashCodeAs(new AncrageRecu(3, tete, new byte[] {4}))
                .isNotEqualTo(new AncrageRecu(4, tete, new byte[] {4})).isNotEqualTo(new AncrageRecu(3, Empreinte.ORIGINE, new byte[] {4}))
                .isNotEqualTo(new AncrageRecu(3, tete, new byte[] {5})).isNotEqualTo("ancrage");
        assertThat(a.hashCode()).isNotEqualTo(new AncrageRecu(3, tete, new byte[] {5}).hashCode()).isNotZero();
        assertThat(a.toString()).isEqualTo("AncrageRecu[3, 1 octets]");
        assertThatThrownBy(() -> new AncrageRecu(0, tete, octets)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AncrageRecu(1, null, octets)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AncrageRecu(1, tete, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void la_forme_canonique_du_sceau_lie_les_bornes_la_tete_et_les_ancrages() {
        List<Entree> c = chaine(3);
        List<Entree> extrait = c.subList(1, 3);
        Ancrage a = new Ancrage(2, c.get(1).empreinte(), JETON);
        AncrageRecu b = new AncrageRecu(3, c.get(2).empreinte(), new byte[] {1});
        String attendu = "f|2|" + c.get(0).empreinte().hex() + "|3|" + c.get(2).empreinte().hex() + "|2:" + c.get(1).empreinte().hex()
                + ",3:" + c.get(2).empreinte().hex();
        assertThat(SceauExport.canonique("f", extrait, List.of(a, b))).isEqualTo(attendu);
        assertThat(SceauExport.empreinte("f", extrait, List.of(a, b))).isEqualTo(Empreinte.calculer(attendu));
        String zero = Empreinte.ORIGINE.hex();
        assertThat(SceauExport.canonique("f", List.of(), List.of())).isEqualTo("f|0|" + zero + "|0|" + zero + "|");
        assertThat(SceauExport.FORME).startsWith("format|premier rang|");
    }

    @Test
    void la_position_d_un_ancrage_annonce_est_controlee_par_rapport_a_l_extrait() {
        List<Entree> c = chaine(2);
        assertThat(ControleAncrage.position(new AncrageRecu(2, c.get(1).empreinte(), new byte[0]), c)).isEmpty();
        assertThat(ControleAncrage.position(new AncrageRecu(2, c.get(0).empreinte(), new byte[0]), c)).hasValue(MotifJeton.EMPREINTE_DIFFERENTE);
        assertThat(ControleAncrage.position(new AncrageRecu(3, c.get(1).empreinte(), new byte[0]), c)).hasValue(MotifJeton.RANG_HORS_EXTRAIT);
        assertThatThrownBy(() -> new ControleAncrage(1, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void les_codes_des_motifs_et_des_verdicts_sont_ceux_du_contrat_interne() {
        assertThat(List.of(MotifJeton.values()).stream().map(MotifJeton::code)).containsExactly("jeton-illisible",
                "empreinte-differente", "rang-hors-extrait", "signature-invalide", "certificat-hors-hierarchie");
        assertThat(List.of(VerdictExport.Etat.values()).stream().map(VerdictExport.Etat::code))
                .containsExactly("integre", "rupture", "jeton-invalide", "sceau-invalide");
        assertThat(new ControleJeton.Valide(T).valide()).isTrue();
        assertThat(new ControleJeton.Invalide(MotifJeton.ILLISIBLE).valide()).isFalse();
        assertThatThrownBy(() -> new ControleJeton.Valide(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ControleJeton.Invalide(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_verdict_retient_la_faute_la_plus_grave() {
        VerificationChaine integre = VerificationChaine.complet(chaine(2));
        VerificationChaine rompue = new VerificationChaine(false, 2, OptionalLong.of(2), Empreinte.ORIGINE, 2);
        ControleAncrage bon = new ControleAncrage(1, new ControleJeton.Valide(T));
        ControleAncrage mauvais = new ControleAncrage(2, new ControleJeton.Invalide(MotifJeton.SIGNATURE_INVALIDE));
        Optional<ControleJeton> sceauBon = Optional.of(new ControleJeton.Valide(T));
        Optional<ControleJeton> sceauMauvais = Optional.of(new ControleJeton.Invalide(MotifJeton.EMPREINTE_DIFFERENTE));

        assertThat(VerdictExport.etablir("f", rompue, List.of(mauvais), sceauMauvais).etat()).isEqualTo(VerdictExport.Etat.RUPTURE);
        VerdictExport jeton = VerdictExport.etablir("f", integre, List.of(bon, mauvais, new ControleAncrage(3, mauvais.controle())), sceauMauvais);
        assertThat(jeton.etat()).isEqualTo(VerdictExport.Etat.JETON_INVALIDE);
        assertThat(jeton.rangJetonInvalide()).hasValue(2);
        assertThat(VerdictExport.etablir("f", integre, List.of(bon), sceauMauvais).etat()).isEqualTo(VerdictExport.Etat.SCEAU_INVALIDE);
        VerdictExport ok = VerdictExport.etablir("f", integre, List.of(bon), sceauBon);
        assertThat(ok.etat()).isEqualTo(VerdictExport.Etat.INTEGRE);
        assertThat(ok.rangJetonInvalide()).isEmpty();
        assertThat(VerdictExport.etablir("f", integre, List.of(), Optional.empty()).etat()).as("format 1, sans sceau")
                .isEqualTo(VerdictExport.Etat.INTEGRE);
        assertThat(ok.format()).isEqualTo("f");
        assertThat(ok.chaine()).isEqualTo(integre);
        assertThat(ok.sceau()).isEqualTo(sceauBon);
        assertThatThrownBy(() -> new VerdictExport(null, VerdictExport.Etat.INTEGRE, integre, List.of(), Optional.empty()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new VerdictExport("f", null, integre, List.of(), Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new VerdictExport("f", VerdictExport.Etat.INTEGRE, null, List.of(), Optional.empty()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new VerdictExport("f", VerdictExport.Etat.INTEGRE, integre, List.of(), null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void l_export_recu_copie_ses_listes_et_son_sceau() {
        List<Entree> c = new ArrayList<>(chaine(1));
        byte[] jeton = {7};
        ExportRecu e = new ExportRecu("f", c, List.of(), Optional.of(new ExportRecu.Sceau(jeton)));
        c.clear();
        jeton[0] = 0;
        assertThat(e.entrees()).hasSize(1);
        ExportRecu.Sceau sceau = e.sceau().orElseThrow();
        sceau.jeton()[0] = 0;
        assertThat(sceau.jeton()).containsExactly(7);
        assertThat(sceau).isEqualTo(new ExportRecu.Sceau(new byte[] {7})).hasSameHashCodeAs(new ExportRecu.Sceau(new byte[] {7}))
                .isNotEqualTo(new ExportRecu.Sceau(new byte[] {8})).isNotEqualTo("sceau");
        assertThat(sceau.hashCode()).isNotEqualTo(new ExportRecu.Sceau(new byte[] {8}).hashCode()).isNotZero();
        assertThat(sceau.toString()).isEqualTo("Sceau[1 octets]");
        assertThatThrownBy(() -> new ExportRecu(null, List.of(), List.of(), Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ExportRecu("f", List.of(), List.of(), null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ExportRecu.Sceau(null)).isInstanceOf(NullPointerException.class);
    }
}
