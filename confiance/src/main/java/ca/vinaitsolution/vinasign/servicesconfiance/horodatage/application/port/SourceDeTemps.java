package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MesureHorloge;

/** Temps de la TSA et, si l'horloge est surveillée, son écart à UTC (VS-161). */
public interface SourceDeTemps {
    MesureHorloge mesurer();
}
