package ca.vinaitsolution.vinasign.confiance.application.port;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Décisions de l'opérateur d'enregistrement transmises à l'autorité d'enregistrement (VS-172), séparées du dépôt et du
 * suivi ({@link AutoriteEnregistrement}). L'autorité contrôle elle-même que l'approbateur diffère du demandeur ; ses
 * refus arrivent en {@link ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee}.
 */
public interface DecisionsEnregistrement {

    /** @param approbateur référence opaque de l'opérateur authentifié */
    void approuver(UUID demande, String approbateur);

    /** @param motif code d'un motif de {@link #motifs()} */
    void refuser(UUID demande, String approbateur, String motif);

    /** Motifs de refus de l'autorité, avec leurs libellés par langue, dans l'ordre d'affichage. */
    List<MotifRefus> motifs();

    record MotifRefus(String code, Map<String, String> libelles, int ordre) {

        public MotifRefus {
            libelles = Map.copyOf(libelles);
        }
    }
}
