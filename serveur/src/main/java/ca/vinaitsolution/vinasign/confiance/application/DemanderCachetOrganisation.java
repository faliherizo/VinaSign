package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.AbonneEvenements;
import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.commun.domain.EvenementMetier;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.SujetCachet;
import java.time.Clock;

/**
 * Organisation vérifiée (VS-122) : son cachet est demandé (VS-171). Rien n'est fait ici qu'enregistrer la demande — la
 * publication est synchrone, dans la transaction de l'inscription, et un module ou une autorité injoignable ne doit pas
 * la faire échouer ; la tâche {@link SuivreCachetsOrganisation} génère la clé et dépose la demande.
 *
 * <p>Le demandeur est l'administrateur qui a validé l'inscription ; une inscription acceptée sans validation humaine (bac
 * à sable) a pour demandeur la plateforme. Dans les deux cas, l'approbation exige un opérateur distinct.
 */
public class DemanderCachetOrganisation implements AbonneEvenements {

    public static final String DEMANDEUR_AUTOMATIQUE = "plateforme-inscription";

    private final CachetsOrganisation cachets;
    private final GenerateurIdentifiant identifiants;
    private final Clock horloge;

    public DemanderCachetOrganisation(CachetsOrganisation cachets, GenerateurIdentifiant identifiants, Clock horloge) {
        this.cachets = cachets;
        this.identifiants = identifiants;
        this.horloge = horloge;
    }

    @Override
    public boolean concerne(String type) {
        return "organisation-inscrite".equals(type);
    }

    @Override
    public void recevoir(EvenementMetier e) {
        String sujet = SujetCachet.de(e.attributs().get("organisation"), e.organisation());
        String demandeur = e.attributs().getOrDefault("validateur", DEMANDEUR_AUTOMATIQUE);
        cachets.ajouter(CachetOrganisation.demander(identifiants.suivant(),
                new CachetOrganisation.Origine(e.organisation(), sujet, demandeur, horloge.instant())));
    }
}
