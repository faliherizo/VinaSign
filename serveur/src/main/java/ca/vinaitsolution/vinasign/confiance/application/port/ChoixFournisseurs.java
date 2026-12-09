package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.time.Instant;
import java.util.Map;

/** Fournisseur de confiance choisi par une organisation, par juridiction (VS-157). */
public interface ChoixFournisseurs {

    /** Choix de l'organisation, par code de juridiction. */
    Map<String, String> de(IdentifiantOrganisation organisation);

    /** Remplace le choix de l'organisation pour cette juridiction. */
    void enregistrer(IdentifiantOrganisation organisation, String juridiction, String fournisseur, Instant le);
}
