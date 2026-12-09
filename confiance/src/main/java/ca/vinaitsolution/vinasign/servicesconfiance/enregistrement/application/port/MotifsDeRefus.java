package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.MotifRefus;
import java.util.List;
import java.util.Map;

/** Référentiel des motifs de refus : seul un motif actif motive un refus ; un motif ajouté en base sert aussitôt. */
public interface MotifsDeRefus {

    boolean actif(MotifRefus motif);

    List<Libelle> actifs();

    /** Un motif et ses libellés, par langue. */
    record Libelle(String code, Map<String, String> libelles, int ordre) {
        public Libelle {
            libelles = Map.copyOf(libelles);
        }
    }
}
