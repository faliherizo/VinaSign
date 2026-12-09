package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.DecisionsEnregistrement;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import java.util.List;
import java.util.UUID;

/**
 * L'opérateur d'enregistrement décide des cachets déposés (VS-171, VS-172) : il voit ceux qui attendent une décision,
 * puis approuve ou refuse avec un motif. La plateforme transmet la décision sous l'identité de l'opérateur ; le
 * certificat délivré est récupéré au passage suivant du suivi, comme pour toute approbation.
 */
public class DeciderCachetOrganisation {

    private final CachetsOrganisation cachets;
    private final DecisionsEnregistrement autorite;
    private final ActeurCourant acteur;

    public DeciderCachetOrganisation(CachetsOrganisation cachets, DecisionsEnregistrement autorite, ActeurCourant acteur) {
        this.cachets = cachets;
        this.autorite = autorite;
        this.acteur = acteur;
    }

    public List<CachetOrganisation> enAttente() {
        return cachets.parEtat(EtatCachet.DEPOSE);
    }

    public void approuver(UUID cachet) {
        autorite.approuver(demande(cachet), acteur.courant().reference());
    }

    public void refuser(UUID cachet, String motif) {
        autorite.refuser(demande(cachet), acteur.courant().reference(), motif);
    }

    public List<DecisionsEnregistrement.MotifRefus> motifs() {
        return autorite.motifs();
    }

    private UUID demande(UUID cachet) {
        return enAttente().stream().filter(c -> c.id().equals(cachet)).findFirst().flatMap(c -> c.suivi().demande())
                .orElseThrow(DecisionCachetRefusee::sansDemandeEnAttente);
    }
}
