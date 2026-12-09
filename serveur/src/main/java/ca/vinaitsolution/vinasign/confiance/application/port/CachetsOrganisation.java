package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import java.time.Instant;
import java.util.List;

/** Cachets des organisations (VS-171) : donnée de la plateforme, suivie par une tâche qui traverse les organisations. */
public interface CachetsOrganisation {

    void ajouter(CachetOrganisation cachet);

    /** Enregistre l'étape suivante d'un cachet ; refusé si un autre passage l'a déjà fait avancer. */
    void avancer(CachetOrganisation precedent, CachetOrganisation suivant);

    List<CachetOrganisation> parEtat(EtatCachet etat);

    /** Cachets émis qui expirent au plus tard à cette limite et dont aucun successeur n'a encore été demandé. */
    List<CachetOrganisation> emisSansSuccesseurAvant(Instant limite);

    /** Cachets émis de l'organisation : au plus un, sauf pendant le remplacement par un renouvellement. */
    List<CachetOrganisation> emisDe(IdentifiantOrganisation organisation);
}
