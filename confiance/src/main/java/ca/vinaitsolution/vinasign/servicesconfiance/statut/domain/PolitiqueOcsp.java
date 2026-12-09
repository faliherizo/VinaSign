package ca.vinaitsolution.vinasign.servicesconfiance.statut.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Règles du répondeur OCSP (VS-180). Une réponse est signée par le délégué d'une seule AC : toutes les questions d'une
 * demande doivent désigner la même AC de ce service, sinon la demande n'est pas autorisée ici. La fenêtre de validité
 * est bornée par la politique de certification : au moins une minute, au plus dix jours (exigence CA/B Forum reprise par
 * la politique Vina).
 */
public record PolitiqueOcsp(Duration validite, int interrogationsMaximales) {

    private static final Duration MINIMUM = Duration.ofMinutes(1);
    private static final Duration MAXIMUM = Duration.ofDays(10);

    public PolitiqueOcsp {
        Objects.requireNonNull(validite, "validité");
        if (validite.compareTo(MINIMUM) < 0 || validite.compareTo(MAXIMUM) > 0) {
            throw new IllegalArgumentException("Validité d'une réponse OCSP : entre une minute et dix jours.");
        }
        if (interrogationsMaximales < 1) {
            throw new IllegalArgumentException("Au moins une question par demande.");
        }
    }

    public sealed interface Decision {
        record Repondre(String autorite) implements Decision {
        }

        record Refuser(RefusOcsp motif) implements Decision {
        }
    }

    public Decision decider(List<Interrogation> interrogations) {
        if (interrogations.isEmpty() || interrogations.size() > interrogationsMaximales) {
            return new Decision.Refuser(RefusOcsp.DEMANDE_MALFORMEE);
        }
        List<Optional<String>> autorites = interrogations.stream().map(Interrogation::autorite).distinct().toList();
        if (autorites.size() != 1 || autorites.get(0).isEmpty()) {
            return new Decision.Refuser(RefusOcsp.NON_AUTORISEE);
        }
        return new Decision.Repondre(autorites.get(0).get());
    }

    public Fenetre fenetre(Instant maintenant) {
        return new Fenetre(maintenant, maintenant.plus(validite));
    }
}
