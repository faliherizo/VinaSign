package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.InventaireUnites;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ObservationSources;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation.ReleveImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SourceDeTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SuiviHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.EtatEmission;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.FenetreLatences;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.SourceTemps;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * État de VinaSign Time sur ce site pour la supervision (VS-161, VS-164) : émet-elle, avec quel écart à UTC, sur quelles
 * sources, depuis quand est-elle hors tolérance, quelle latence ; et ses unités d'horodatage (VS-162).
 */
public class SuperviserHorodatage {

    /** Ce que la supervision lit de l'horloge et des demandes. */
    public record Mesures(SourceDeTemps temps, SuiviHorloge suivi, ObservationSources sources, MesureLatences latences) {
    }

    /** Horloge : décision d'émission, dernier relevé, tolérance, début de la sortie de tolérance en cours. */
    public record Horloge(EtatEmission emission, Optional<ReleveSynchronisation> releve, Duration tolerance,
                          Optional<Instant> horsToleranceDepuis) {
    }

    /** Latences sur la fenêtre glissante. */
    public record Latences(FenetreLatences.Resume resume, Duration fenetre) {
    }

    /**
     * @param detail détail par source ; vide sans surveillance ou si chrony ne répond pas
     * @param lues   faux si le détail n'a pas pu être lu : le total est alors inconnu
     */
    public record Sources(List<SourceTemps> detail, boolean lues) {
    }

    public record Etat(Horloge horloge, Latences latences, Sources sources) {
    }

    /** Unité d'horodatage et si elle signe à cet instant. */
    public record Unite(InventaireUnites.Unite unite, boolean enService) {
    }

    private final Mesures mesures;
    private final PolitiqueHorodatage politique;
    private final InventaireUnites unites;
    private final Clock horloge;

    public SuperviserHorodatage(Mesures mesures, PolitiqueHorodatage politique, InventaireUnites unites, Clock horloge) {
        this.mesures = mesures;
        this.politique = politique;
        this.unites = unites;
        this.horloge = horloge;
    }

    public Etat etat() {
        Optional<ReleveSynchronisation> releve = mesures.suivi().dernierReleve();
        EtatEmission emission = EtatEmission.de(politique, mesures.temps().mesurer(), releve.isPresent());
        Optional<List<SourceTemps>> sources = sources();
        return new Etat(new Horloge(emission, releve, politique.tolerance(), mesures.suivi().horsToleranceDepuis()),
                new Latences(mesures.latences().resume(), mesures.latences().fenetre()),
                new Sources(sources.orElse(List.of()), sources.isPresent()));
    }

    public List<Unite> unites() {
        Instant maintenant = horloge.instant();
        return unites.unites().stream().map(u -> new Unite(u, u.periode().couvre(maintenant))).toList();
    }

    /** Une supervision ne tombe pas parce que chrony se tait : le détail manque, le reste est servi. */
    private Optional<List<SourceTemps>> sources() {
        try {
            return Optional.of(mesures.sources().sources());
        } catch (ReleveImpossible muet) {
            return Optional.empty();
        }
    }
}
