package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;
import ca.vinaitsolution.vinasign.confiance.domain.AncreDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.EmpreinteAncre;
import ca.vinaitsolution.vinasign.confiance.domain.ListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.ListeDeConfiance.HistoriqueIncoherent;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee;
import ca.vinaitsolution.vinasign.confiance.domain.OperationListe;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListeDeConfianceDomaineTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");
    private static final Acteur ADMIN = new Acteur("exploitation");
    static final AncreDeConfiance RACINE = ancre('a');
    static final AncreDeConfiance AUTRE = ancre('b');

    static AncreDeConfiance ancre(char c) {
        return new AncreDeConfiance(new EmpreinteAncre(String.valueOf(c).repeat(64)), "CN=" + c, T0.plusSeconds(3600), new byte[] { (byte) c });
    }

    private static ModificationListe modification(long version, OperationListe op, AncreDeConfiance a) {
        return new ModificationListe(version, op, a, "nouvelle-ac", ADMIN, T0);
    }

    @Test
    void le_rejeu_de_l_historique_donne_la_liste_courante_et_sa_version() {
        ListeDeConfiance liste = ListeDeConfiance.rejouer(List.of(modification(1, OperationListe.AJOUT, RACINE),
                modification(2, OperationListe.AJOUT, AUTRE), modification(3, OperationListe.RETRAIT, RACINE)));
        assertThat(liste.version()).isEqualTo(3);
        assertThat(liste.ancres()).containsExactly(AUTRE);
        assertThat(liste.reconnait(AUTRE.empreinte())).isTrue();
        assertThat(liste.reconnait(RACINE.empreinte())).isFalse();
        assertThat(ListeDeConfiance.rejouer(List.of()).version()).isZero();
        assertThat(ListeDeConfiance.vide().ancres()).isEmpty();
    }

    @Test
    void une_modification_produit_la_version_suivante_sans_changer_la_liste() {
        ListeDeConfiance liste = ListeDeConfiance.rejouer(List.of(modification(1, OperationListe.AJOUT, RACINE)));
        ModificationListe ajout = liste.modifier(OperationListe.AJOUT, AUTRE, "renouvellement", ADMIN, T0);
        assertThat(ajout).isEqualTo(new ModificationListe(2, OperationListe.AJOUT, AUTRE, "renouvellement", ADMIN, T0));
        assertThat(liste.ancres()).containsExactly(RACINE);
        assertThat(liste.modifier(OperationListe.RETRAIT, RACINE, "fin-de-vie", ADMIN, T0).version()).isEqualTo(2);
        assertThat(liste.ancre(RACINE.empreinte())).isEqualTo(RACINE);
    }

    @Test
    void ajouter_deux_fois_ou_retirer_une_absente_est_refuse_avec_sa_nature() {
        ListeDeConfiance liste = ListeDeConfiance.rejouer(List.of(modification(1, OperationListe.AJOUT, RACINE)));
        assertThatThrownBy(() -> liste.modifier(OperationListe.AJOUT, RACINE, "nouvelle-ac", ADMIN, T0))
                .isInstanceOf(ModificationRefusee.AncreDejaPresente.class)
                .satisfies(e -> assertThat(((ErreurMetier) e).nature()).isEqualTo(ErreurMetier.Nature.CONFLIT));
        assertThatThrownBy(() -> liste.modifier(OperationListe.RETRAIT, AUTRE, "fin-de-vie", ADMIN, T0))
                .isInstanceOf(ModificationRefusee.AncreAbsente.class)
                .satisfies(e -> assertThat(((ErreurMetier) e).nature()).isEqualTo(ErreurMetier.Nature.INTROUVABLE));
        assertThatThrownBy(() -> liste.ancre(AUTRE.empreinte())).isInstanceOf(ModificationRefusee.AncreAbsente.class);
    }

    @Test
    void un_historique_altere_est_detecte_au_rejeu() {
        assertThatThrownBy(() -> ListeDeConfiance.rejouer(List.of(modification(2, OperationListe.AJOUT, RACINE))))
                .isInstanceOf(HistoriqueIncoherent.class).hasMessageContaining("version 2 après 0");
        assertThatThrownBy(() -> ListeDeConfiance.rejouer(List.of(modification(1, OperationListe.AJOUT, RACINE),
                modification(1, OperationListe.AJOUT, AUTRE)))).hasMessageContaining("version 1 après 1");
        assertThatThrownBy(() -> ListeDeConfiance.rejouer(List.of(modification(1, OperationListe.RETRAIT, RACINE))))
                .isInstanceOf(HistoriqueIncoherent.class).hasMessageContaining("version 1 : Ancre absente");
    }

    @Test
    void les_operations_se_lisent_par_leur_code_de_referentiel() {
        assertThat(OperationListe.deCode("ajout")).isEqualTo(OperationListe.AJOUT);
        assertThat(OperationListe.deCode("retrait")).isEqualTo(OperationListe.RETRAIT);
        assertThat(OperationListe.RETRAIT.code()).isEqualTo("retrait");
        assertThatThrownBy(() -> OperationListe.deCode("remplacement")).hasMessageContaining("remplacement");
    }

    @Test
    void les_valeurs_du_domaine_refusent_l_incomplet() {
        byte[] der = { 1 };
        EmpreinteAncre e = RACINE.empreinte();
        assertThatThrownBy(() -> new EmpreinteAncre(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new EmpreinteAncre("A".repeat(64))).hasMessageContaining("minuscules");
        assertThatThrownBy(() -> new EmpreinteAncre("a".repeat(63))).hasMessageContaining("minuscules");
        assertThatThrownBy(() -> new AncreDeConfiance(null, "CN=x", T0, der)).hasMessageContaining("empreinte");
        assertThatThrownBy(() -> new AncreDeConfiance(e, null, T0, der)).hasMessageContaining("sujet");
        assertThatThrownBy(() -> new AncreDeConfiance(e, "CN=x", null, der)).hasMessageContaining("fin");
        assertThatThrownBy(() -> new AncreDeConfiance(e, "CN=x", T0, null)).hasMessageContaining("sans certificat");
        assertThatThrownBy(() -> new AncreDeConfiance(e, "CN=x", T0, new byte[0])).hasMessageContaining("sans certificat");
        assertThatThrownBy(() -> new ModificationListe(0, OperationListe.AJOUT, RACINE, "m", ADMIN, T0)).hasMessageContaining("à partir de 1");
        assertThatThrownBy(() -> new ModificationListe(1, null, RACINE, "m", ADMIN, T0)).hasMessageContaining("opération");
        assertThatThrownBy(() -> new ModificationListe(1, OperationListe.AJOUT, null, "m", ADMIN, T0)).hasMessageContaining("ancre");
        assertThatThrownBy(() -> new ModificationListe(1, OperationListe.AJOUT, RACINE, null, ADMIN, T0)).hasMessageContaining("motif");
        assertThatThrownBy(() -> new ModificationListe(1, OperationListe.AJOUT, RACINE, "m", null, T0)).hasMessageContaining("acteur");
        assertThatThrownBy(() -> new ModificationListe(1, OperationListe.AJOUT, RACINE, "m", ADMIN, null)).hasMessageContaining("instant");
    }

    @Test
    void le_certificat_d_une_ancre_est_copie_a_l_entree_et_a_la_sortie() {
        byte[] der = { 7 };
        AncreDeConfiance a = new AncreDeConfiance(RACINE.empreinte(), "CN=x", T0, der);
        der[0] = 0;
        a.certificat()[0] = 0;
        assertThat(a.certificat()).containsExactly(7);
    }

    @Test
    void chaque_refus_porte_son_type_de_probleme() {
        assertThat(new ModificationRefusee.CertificatNonAncre("x").type()).isEqualTo("certificat-non-ancre");
        assertThat(new ModificationRefusee.MotifInapplicable("fin-de-vie", OperationListe.AJOUT).getMessage())
                .contains("« fin-de-vie »", "« ajout »");
        assertThat(new ModificationRefusee.ListeModifieeEntreTemps(4).nature()).isEqualTo(ErreurMetier.Nature.CONFLIT);
        assertThat(new ModificationRefusee.AncreDejaPresente(RACINE.empreinte()).type()).isEqualTo("ancre-deja-presente");
        assertThat(new ModificationRefusee.AncreAbsente(RACINE.empreinte()).type()).isEqualTo("ancre-absente");
    }
}
