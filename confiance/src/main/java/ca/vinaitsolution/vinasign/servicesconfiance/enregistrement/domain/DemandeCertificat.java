package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Demande de certificat devant l'autorité d'enregistrement (VS-172). Elle se décide une seule fois, par un opérateur
 * distinct de celui qui l'a déposée ; un refus porte toujours un motif.
 */
public record DemandeCertificat(UUID id, ObjetDemande objet, Depot depot, Optional<Decision> decision) {

    public DemandeCertificat {
        Objects.requireNonNull(id, "identifiant");
        Objects.requireNonNull(objet, "objet");
        Objects.requireNonNull(depot, "dépôt");
        Objects.requireNonNull(decision, "décision");
    }

    public static DemandeCertificat deposer(UUID id, ObjetDemande objet, Depot depot) {
        return new DemandeCertificat(id, objet, depot, Optional.empty());
    }

    public EtatDemande etat() {
        return decision.map(Decision::issue).orElse(EtatDemande.EN_ATTENTE);
    }

    public DemandeCertificat approuver(Operateur approbateur, Instant le) {
        return decider(new Decision(approbateur, le, Optional.empty()));
    }

    public DemandeCertificat refuser(Operateur approbateur, MotifRefus motif, Instant le) {
        return decider(new Decision(approbateur, le, Optional.of(motif)));
    }

    /** Référence de journal de la demande. */
    public String reference() {
        return "demande:" + id;
    }

    private DemandeCertificat decider(Decision nouvelle) {
        if (decision.isPresent()) {
            throw new DemandeDejaDecidee();
        }
        if (nouvelle.approbateur().equals(depot.demandeur())) {
            throw new ApprobateurNonDistinct();
        }
        return new DemandeCertificat(id, objet, depot, Optional.of(nouvelle));
    }
}
