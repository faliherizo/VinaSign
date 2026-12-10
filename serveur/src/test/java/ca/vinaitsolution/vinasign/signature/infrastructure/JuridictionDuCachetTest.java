package ca.vinaitsolution.vinasign.signature.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.commun.application.port.FournisseursDeConfiance;
import ca.vinaitsolution.vinasign.commun.application.port.ScellementOrganisations;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import ca.vinaitsolution.vinasign.signature.application.port.CachetsDesOrganisations;
import ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * VS-157 : la juridiction portée par l'enveloppe choisit le fournisseur qui scelle ; sans elle, celle de la plateforme.
 * Le fournisseur « tiers » n'est retenu par l'organisation que pour le Québec.
 */
class JuridictionDuCachetTest {

    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.randomUUID());

    private final FournisseursDeConfiance tiersAuQuebec = new FournisseursDeConfiance() {
        @Override
        public String adaptateur(IdentifiantOrganisation organisation) {
            return adaptateur(organisation, null);
        }

        @Override
        public String adaptateur(IdentifiantOrganisation organisation, String juridiction) {
            return "ca-qc".equals(juridiction) ? "tiers" : "vina";
        }
    };
    private final Cachet plateforme = mock(Cachet.class);
    private final Cachet tiers = mock(Cachet.class);
    private final CachetsParFournisseur parFournisseur = new CachetsParFournisseur(Map.of("vina", plateforme, "tiers", tiers), tiersAuQuebec);

    @Test
    void le_registre_rend_le_cachet_du_fournisseur_de_la_juridiction() {
        assertThat(parFournisseur.de(ORG, "ca-qc")).isSameAs(tiers);
        assertThat(parFournisseur.de(ORG, "ca")).isSameAs(plateforme);
        assertThat(parFournisseur.de(ORG)).isSameAs(plateforme);
    }

    @Test
    void le_cachet_propre_cede_au_fournisseur_choisi_pour_la_juridiction() {
        CachetsEmis emis = mock(CachetsEmis.class);
        var propres = new CachetsPropresDesOrganisations(parFournisseur, tiersAuQuebec,
                new CachetsPropresDesOrganisations.Propres(emis, "vina", c -> mock(Cachet.class)));

        assertThat(propres.de(ORG, "ca-qc")).isSameAs(tiers);
        verifyNoInteractions(emis);
        when(emis.de(ORG)).thenReturn(java.util.Optional.empty());
        assertThat(propres.de(ORG, "ca")).as("non émis : la plateforme").isSameAs(plateforme);
        assertThat(propres.de(ORG)).isSameAs(plateforme);
    }

    @Test
    void le_scellement_passe_la_juridiction_au_choix_du_cachet() {
        when(tiers.scellerPdf(new byte[] {1}, "m")).thenReturn(new byte[] {9});
        when(plateforme.scellerPdf(new byte[] {1}, "m")).thenReturn(new byte[] {5});
        var scellement = new ScellementParOrganisation(parFournisseur);

        assertThat(scellement.scellerPdf(ORG, "ca-qc", new byte[] {1}, "m")).containsExactly(9);
        assertThat(scellement.scellerPdf(ORG, null, new byte[] {1}, "m")).containsExactly(5);
    }

    @Test
    void une_implementation_sans_juridiction_rend_le_choix_de_la_plateforme() {
        FournisseursDeConfiance fournisseurs = organisation -> "vina";
        CachetsDesOrganisations cachets = organisation -> plateforme;
        when(plateforme.scellerPdf(new byte[] {1}, "m")).thenReturn(new byte[] {5});
        ScellementOrganisations scellement = (organisation, pdf, motif) -> cachets.de(organisation).scellerPdf(pdf, motif);

        assertThat(fournisseurs.adaptateur(ORG, "ca-qc")).isEqualTo("vina");
        assertThat(cachets.de(ORG, "ca-qc")).isSameAs(plateforme);
        assertThat(scellement.scellerPdf(ORG, "ca-qc", new byte[] {1}, "m")).containsExactly(5);
    }
}
