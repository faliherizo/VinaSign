package ca.vinaitsolution.vinasign.confiance;

import static ca.vinaitsolution.vinasign.confiance.ListeDeConfianceDomaineTest.AUTRE;
import static ca.vinaitsolution.vinasign.confiance.ListeDeConfianceDomaineTest.RACINE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.confiance.application.ConsulterListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.application.ModifierListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.HistoriqueListe;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee;
import ca.vinaitsolution.vinasign.confiance.domain.OperationListe;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.TypeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentielInconnue;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ModifierListeDeConfianceTest {

    private static final Instant T0 = Instant.parse("2027-02-01T00:00:00Z");
    private static final TypeReferentiel MOTIFS = new TypeReferentiel(new CodeReferentiel("motif-liste-confiance"),
            Libelles.de(Map.of("fr", "Motif")), List.of(motif("nouvelle-ac", "ajout"), motif("fin-de-vie", "retrait"),
            motif("sans-operation", null)));

    private static ValeurReferentiel motif(String code, String operation) {
        return new ValeurReferentiel(new CodeReferentiel(code), Libelles.de(Map.of("fr", code)), 1,
                operation == null ? Map.of() : Map.of("operation", operation), true);
    }

    private final List<ModificationListe> consignees = new ArrayList<>();
    private boolean devancee;
    private final HistoriqueListe historique = new HistoriqueListe() {
        @Override
        public List<ModificationListe> toutes() {
            return List.copyOf(consignees);
        }

        @Override
        public void consigner(ModificationListe modification) {
            if (devancee) {
                throw new ModificationRefusee.ListeModifieeEntreTemps(modification.version());
            }
            consignees.add(modification);
        }
    };

    private final ModifierListeDeConfiance modifier = new ModifierListeDeConfiance(historique,
            der -> der[0] == 'a' ? RACINE : AUTRE,
            new ExigerValeurReferentiel(new ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels() {
                @Override
                public List<TypeReferentiel> types() {
                    return List.of(MOTIFS);
                }

                @Override
                public Optional<TypeReferentiel> type(CodeReferentiel code) {
                    return Optional.of(MOTIFS).filter(t -> t.code().equals(code));
                }
            }),
            new ModifierListeDeConfiance.Contexte(() -> new Acteur("exploitation"), Clock.fixed(T0, ZoneOffset.UTC)));

    @Test
    void un_ajout_puis_un_retrait_consignent_deux_versions_avec_acteur_motif_et_instant() {
        assertThat(modifier.ajouter(new byte[] { 'a' }, "nouvelle-ac")).isEqualTo(new ModificationListe(1, OperationListe.AJOUT,
                RACINE, "nouvelle-ac", new Acteur("exploitation"), T0));
        assertThat(modifier.retirer(RACINE.empreinte(), "fin-de-vie").version()).isEqualTo(2);
        ConsulterListeDeConfiance consulter = new ConsulterListeDeConfiance(historique);
        assertThat(consulter.historique()).extracting(ModificationListe::operation)
                .containsExactly(OperationListe.AJOUT, OperationListe.RETRAIT);
        assertThat(consulter.courante().ancres()).isEmpty();
        assertThat(consulter.courantes()).isEmpty();
    }

    @Test
    void les_ancres_courantes_sont_rendues_en_der() {
        modifier.ajouter(new byte[] { 'a' }, "nouvelle-ac");
        modifier.ajouter(new byte[] { 'b' }, "nouvelle-ac");
        assertThat(new ConsulterListeDeConfiance(historique).courantes()).containsExactly(RACINE.certificat(), AUTRE.certificat());
    }

    /** VS-191 : le rapport de vérification cite la version de la liste contre laquelle il a vérifié. */
    @Test
    void la_version_courante_est_celle_de_la_derniere_modification() {
        assertThat(new ConsulterListeDeConfiance(historique).version()).isZero();
        modifier.ajouter(new byte[] { 'a' }, "nouvelle-ac");
        modifier.ajouter(new byte[] { 'b' }, "nouvelle-ac");
        assertThat(new ConsulterListeDeConfiance(historique).version()).isEqualTo(2);
    }

    @Test
    void un_motif_d_une_autre_operation_ou_hors_referentiel_est_refuse_sans_rien_consigner() {
        assertThatThrownBy(() -> modifier.ajouter(new byte[] { 'a' }, "fin-de-vie")).isInstanceOf(ModificationRefusee.MotifInapplicable.class);
        assertThatThrownBy(() -> modifier.ajouter(new byte[] { 'a' }, "sans-operation")).isInstanceOf(ModificationRefusee.MotifInapplicable.class);
        assertThatThrownBy(() -> modifier.retirer(RACINE.empreinte(), "nouvelle-ac")).isInstanceOf(ModificationRefusee.MotifInapplicable.class);
        assertThatThrownBy(() -> modifier.ajouter(new byte[] { 'a' }, "invente")).isInstanceOf(ValeurReferentielInconnue.class);
        assertThat(consignees).isEmpty();
    }

    @Test
    void retirer_une_ancre_absente_ou_modifier_une_version_deja_ecrite_est_refuse() {
        assertThatThrownBy(() -> modifier.retirer(RACINE.empreinte(), "fin-de-vie")).isInstanceOf(ModificationRefusee.AncreAbsente.class);
        devancee = true;
        assertThatThrownBy(() -> modifier.ajouter(new byte[] { 'a' }, "nouvelle-ac"))
                .isInstanceOf(ModificationRefusee.ListeModifieeEntreTemps.class).hasMessageContaining("version 1");
    }
}
