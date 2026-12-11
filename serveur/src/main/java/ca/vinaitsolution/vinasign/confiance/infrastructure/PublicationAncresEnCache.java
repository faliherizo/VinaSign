package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.confiance.application.port.PublicationAncres;
import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Ancres gardées en mémoire un temps borné : la page est publique, et chaque lecture coûte plusieurs appels au service
 * de confiance (empreintes, une CRL par AC, politiques). Une seule lecture à la fois, pour qu'un afflux ne se change pas
 * en autant d'appels. Si le service ne répond plus, la dernière lecture réussie reste servie jusqu'à la prochaine
 * tentative ; sans lecture réussie, l'indisponibilité remonte.
 */
class PublicationAncresEnCache implements PublicationAncres {

    private final PublicationAncres source;
    private final Duration duree;
    private final Clock horloge;
    private Optional<AncresPubliees> memoire;
    private Instant lueLe;

    PublicationAncresEnCache(PublicationAncres source, Duration duree, Clock horloge) {
        this.source = source;
        this.duree = duree;
        this.horloge = horloge;
    }

    @Override
    public synchronized Optional<AncresPubliees> lire() {
        Instant maintenant = horloge.instant();
        if (memoire != null && maintenant.isBefore(lueLe.plus(duree))) {
            return memoire;
        }
        try {
            memoire = source.lire();
        } catch (IllegalStateException indisponible) {
            if (memoire == null) {
                throw indisponible;
            }
        }
        lueLe = maintenant;
        return memoire;
    }
}
