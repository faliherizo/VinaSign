package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.FournisseursDeConfiance;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.ChoixFournisseurs;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import java.util.Optional;

/**
 * Fournisseur de confiance effectif d'une organisation (VS-157) dans la juridiction de l'enveloppe, sinon dans celle de
 * la plateforme, lue de la configuration.
 */
public class ResoudreFournisseurConfiance implements FournisseursDeConfiance {

    private final Referentiels referentiels;
    private final ChoixFournisseurs choix;
    private final String juridiction;

    public ResoudreFournisseurConfiance(Referentiels referentiels, ChoixFournisseurs choix, String juridiction) {
        this.referentiels = referentiels;
        this.choix = choix;
        this.juridiction = juridiction;
    }

    @Override
    public String adaptateur(IdentifiantOrganisation organisation) {
        return adaptateur(organisation, null);
    }

    /** Juridiction de l'enveloppe si elle en porte une, sinon celle de la plateforme. */
    @Override
    public String adaptateur(IdentifiantOrganisation organisation, String juridictionEnveloppe) {
        String applicable = juridictionEnveloppe == null ? juridiction : juridictionEnveloppe;
        return CataloguesFournisseurs.lire(referentiels)
                .effectif(applicable, Optional.ofNullable(choix.de(organisation).get(applicable))).adaptateur();
    }
}
