package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.confiance.application.port.AnnuaireOperateurs;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.DecisionsEnregistrement;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'opérateur d'enregistrement décide des cachets déposés (VS-171, VS-172) : il voit ceux qui attendent une décision,
 * puis approuve ou refuse avec un motif. La plateforme transmet la décision sous l'identité de l'opérateur ; le
 * certificat délivré est récupéré au passage suivant du suivi, comme pour toute approbation.
 */
public class DeciderCachetOrganisation {

    /** Ce que l'écran montre de chaque demande : l'émission configurée et les noms connus du personnel. */
    public record Presentation(DossierCachet.Emission emission, AnnuaireOperateurs annuaire) {
    }

    private final CachetsOrganisation cachets;
    private final DecisionsEnregistrement autorite;
    private final ActeurCourant acteur;
    private final Presentation presentation;

    public DeciderCachetOrganisation(CachetsOrganisation cachets, DecisionsEnregistrement autorite, ActeurCourant acteur,
                                     Presentation presentation) {
        this.cachets = cachets;
        this.autorite = autorite;
        this.acteur = acteur;
        this.presentation = presentation;
    }

    public List<CachetOrganisation> enAttente() {
        return cachets.parEtat(EtatCachet.DEPOSE);
    }

    /** Demandes en attente, chacune avec ce qu'il faut pour décider, et si la personne connectée le peut. */
    public List<DossierCachet> dossiers() {
        return dossiers(enAttente());
    }

    /** Une demande en attente ; une autre (inconnue, déjà décidée) est introuvable. */
    public DossierCachet dossier(UUID cachet) {
        return dossiers(enAttente().stream().filter(c -> c.id().equals(cachet)).toList()).stream().findFirst()
                .orElseThrow(DecisionCachetRefusee::sansDemandeEnAttente);
    }

    /**
     * L'autorité compare les identifiants opaques transmis ({@link IdentifiantOperateur}) : la même forme sert ici à dire,
     * avant le clic, que la personne connectée a demandé le cachet.
     */
    private List<DossierCachet> dossiers(List<CachetOrganisation> liste) {
        String moi = IdentifiantOperateur.de(acteur.courant().reference());
        Map<String, String> noms = presentation.annuaire().noms(liste.stream().map(c -> IdentifiantOperateur.de(c.origine().demandeur()))
                .distinct().toList());
        return liste.stream().map(c -> {
            String demandeur = IdentifiantOperateur.de(c.origine().demandeur());
            return new DossierCachet(c, presentation.emission(), noms.get(demandeur), moi.equals(demandeur));
        }).toList();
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
