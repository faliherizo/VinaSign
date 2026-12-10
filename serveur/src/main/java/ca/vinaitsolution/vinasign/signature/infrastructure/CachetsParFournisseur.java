package ca.vinaitsolution.vinasign.signature.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.AdaptateursDeConfiance;
import ca.vinaitsolution.vinasign.commun.application.port.FournisseursDeConfiance;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import ca.vinaitsolution.vinasign.signature.application.port.CachetsDesOrganisations;
import java.util.Map;
import java.util.Set;

/**
 * Registre des adaptateurs de fournisseur de confiance (VS-157, VS-ADR-011) : un cachet par code d'adaptateur, construit
 * de la configuration. Le métier ne compare jamais un code de fournisseur ; il demande le cachet de l'organisation.
 */
public class CachetsParFournisseur implements CachetsDesOrganisations, AdaptateursDeConfiance {

    private final Map<String, Cachet> adaptateurs;
    private final FournisseursDeConfiance fournisseurs;

    public CachetsParFournisseur(Map<String, Cachet> adaptateurs, FournisseursDeConfiance fournisseurs) {
        this.adaptateurs = Map.copyOf(adaptateurs);
        this.fournisseurs = fournisseurs;
    }

    @Override
    public Cachet de(IdentifiantOrganisation organisation) {
        return de(organisation, null);
    }

    @Override
    public Cachet de(IdentifiantOrganisation organisation, String juridiction) {
        String adaptateur = fournisseurs.adaptateur(organisation, juridiction);
        Cachet cachet = adaptateurs.get(adaptateur);
        if (cachet == null) {
            throw new IllegalStateException("Adaptateur de fournisseur de confiance « " + adaptateur + " » absent de la configuration.");
        }
        return cachet;
    }

    @Override
    public Set<String> disponibles() {
        return adaptateurs.keySet();
    }
}
