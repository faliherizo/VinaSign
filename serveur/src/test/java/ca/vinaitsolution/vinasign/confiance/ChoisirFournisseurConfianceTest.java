package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.commun.domain.EvenementAudit;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.confiance.application.ChoisirFournisseurConfiance;
import ca.vinaitsolution.vinasign.confiance.application.ResoudreFournisseurConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.ChoixFournisseurs;
import ca.vinaitsolution.vinasign.confiance.domain.ChoixFournisseurRefuse;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ReferentielInconnu;
import ca.vinaitsolution.vinasign.referentiel.domain.TypeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentielInconnue;
import java.time.Clock;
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

/** VS-157 — choix et résolution du fournisseur de confiance, sur des référentiels et un stockage en mémoire. */
class ChoisirFournisseurConfianceTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-06T12:00:00Z");
    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.fromString("0b6f6a39-5b5a-4b7e-9a0c-6d1c2f7f2c11"));
    private static final UUID EVENEMENT = UUID.fromString("7d1f4a52-0a36-4d1b-8a7e-3b5d5e3f9c20");

    /** Choix en mémoire. */
    static final class Choix implements ChoixFournisseurs {
        final Map<IdentifiantOrganisation, Map<String, String>> parOrganisation = new HashMap<>();
        Instant le;

        @Override
        public Map<String, String> de(IdentifiantOrganisation organisation) {
            return Map.copyOf(parOrganisation.getOrDefault(organisation, Map.of()));
        }

        @Override
        public void enregistrer(IdentifiantOrganisation organisation, String juridiction, String fournisseur, Instant le) {
            parOrganisation.computeIfAbsent(organisation, o -> new HashMap<>()).put(juridiction, fournisseur);
            this.le = le;
        }
    }

    private static ValeurReferentiel valeur(String code, int ordre, Map<String, String> attributs) {
        return new ValeurReferentiel(new CodeReferentiel(code), Libelles.de(Map.of("fr", code)), ordre, attributs, true);
    }

    private static TypeReferentiel type(String code, ValeurReferentiel... valeurs) {
        return new TypeReferentiel(new CodeReferentiel(code), Libelles.de(Map.of("fr", code)), List.of(valeurs));
    }

    private static final List<TypeReferentiel> TYPES = List.of(
            type("juridiction", valeur("ca-qc", 1, Map.of()), valeur("ca", 2, Map.of())),
            type("fournisseur-confiance",
                    valeur("vinasign-trust", 1, Map.of("adaptateur", "plateforme", "par-defaut", "true")),
                    valeur("tiers-qc", 2, Map.of("adaptateur", "tiers", "juridictions", " ca-qc  ca-on ")),
                    valeur("sans-adaptateur", 3, Map.of())));

    private static Referentiels referentiels(List<TypeReferentiel> types) {
        return new Referentiels() {
            @Override
            public List<TypeReferentiel> types() {
                return types;
            }

            @Override
            public Optional<TypeReferentiel> type(CodeReferentiel code) {
                return types.stream().filter(t -> t.code().equals(code)).findFirst();
            }
        };
    }

    private final Choix choix = new Choix();
    private final List<EvenementAudit> audit = new ArrayList<>();
    private final Acteur acteur = new Acteur("utilisateur:admin-1");

    private ChoisirFournisseurConfiance cas(Optional<IdentifiantOrganisation> organisation) {
        Referentiels r = referentiels(TYPES);
        return new ChoisirFournisseurConfiance(choix, new ChoisirFournisseurConfiance.Sources(r, new ExigerValeurReferentiel(r),
                () -> Set.of("plateforme", "tiers", "sans-adaptateur")),
                new ChoisirFournisseurConfiance.Contexte(() -> organisation, () -> acteur, audit::add, () -> EVENEMENT,
                        Clock.fixed(MAINTENANT, ZoneOffset.UTC)));
    }

    @Test
    void la_consultation_donne_le_fournisseur_effectif_de_chaque_juridiction_active() {
        choix.enregistrer(ORG, "ca-qc", "tiers-qc", MAINTENANT);
        choix.enregistrer(ORG, "ca", "tiers-qc", MAINTENANT);
        assertThat(cas(Optional.of(ORG)).consulter()).containsExactly(
                new ChoisirFournisseurConfiance.Vue("ca-qc", "tiers-qc", true),
                new ChoisirFournisseurConfiance.Vue("ca", "vinasign-trust", false));
    }

    @Test
    void un_choix_valide_est_enregistre_date_et_consigne() {
        var vue = cas(Optional.of(ORG)).choisir("ca-qc", "tiers-qc");
        assertThat(vue).isEqualTo(new ChoisirFournisseurConfiance.Vue("ca-qc", "tiers-qc", true));
        assertThat(choix.de(ORG)).containsEntry("ca-qc", "tiers-qc");
        assertThat(choix.le).isEqualTo(MAINTENANT);
        assertThat(audit).containsExactly(new EvenementAudit(EVENEMENT, ORG, acteur, "fournisseur-confiance-choisi", "ca-qc:tiers-qc", MAINTENANT));
    }

    @Test
    void un_choix_refuse_n_enregistre_ni_ne_consigne_rien() {
        ChoisirFournisseurConfiance cas = cas(Optional.of(ORG));
        assertThatThrownBy(() -> cas.choisir("zz", "vinasign-trust")).isInstanceOf(ValeurReferentielInconnue.class);
        assertThatThrownBy(() -> cas.choisir("ca", "tiers-qc")).isInstanceOf(ChoixFournisseurRefuse.HorsJuridiction.class);
        assertThat(choix.parOrganisation).isEmpty();
        assertThat(audit).isEmpty();
    }

    @Test
    void sans_organisation_rien_ne_se_consulte_ni_ne_se_choisit() {
        ChoisirFournisseurConfiance cas = cas(Optional.empty());
        assertThatThrownBy(cas::consulter).isInstanceOf(IllegalArgumentException.class).hasMessage("Organisation requise.");
        assertThatThrownBy(() -> cas.choisir("ca-qc", "vinasign-trust")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void la_resolution_rend_l_adaptateur_du_fournisseur_effectif_dans_la_juridiction_de_la_plateforme() {
        Referentiels r = referentiels(TYPES);
        assertThat(new ResoudreFournisseurConfiance(r, choix, "ca-qc").adaptateur(ORG)).isEqualTo("plateforme");
        choix.enregistrer(ORG, "ca-qc", "tiers-qc", MAINTENANT);
        choix.enregistrer(ORG, "ca", "sans-adaptateur", MAINTENANT);
        assertThat(new ResoudreFournisseurConfiance(r, choix, "ca-qc").adaptateur(ORG)).isEqualTo("tiers");
        assertThat(new ResoudreFournisseurConfiance(r, choix, "ca").adaptateur(ORG)).as("adaptateur absent : le code").isEqualTo("sans-adaptateur");
    }

    @Test
    void la_juridiction_de_l_enveloppe_prime_sur_celle_de_la_plateforme() {
        Referentiels r = referentiels(TYPES);
        choix.enregistrer(ORG, "ca-qc", "tiers-qc", MAINTENANT);
        ResoudreFournisseurConfiance resolution = new ResoudreFournisseurConfiance(r, choix, "ca");
        assertThat(resolution.adaptateur(ORG, "ca-qc")).isEqualTo("tiers");
        assertThat(resolution.adaptateur(ORG, null)).as("sans juridiction : celle de la plateforme").isEqualTo("plateforme");
        assertThat(resolution.adaptateur(ORG)).isEqualTo("plateforme");
    }

    @Test
    void un_referentiel_absent_est_signale() {
        Referentiels vide = referentiels(List.of());
        assertThatThrownBy(() -> new ResoudreFournisseurConfiance(vide, choix, "ca-qc").adaptateur(ORG)).isInstanceOf(ReferentielInconnu.class);
    }
}
