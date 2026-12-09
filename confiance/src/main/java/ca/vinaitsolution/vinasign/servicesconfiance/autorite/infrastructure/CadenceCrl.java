package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.time.Duration;

/** Cadence configurée des CRL d'une AC en ligne : période de publication et validité (nextUpdate). */
public record CadenceCrl(Duration periode, Duration validite) {
}
