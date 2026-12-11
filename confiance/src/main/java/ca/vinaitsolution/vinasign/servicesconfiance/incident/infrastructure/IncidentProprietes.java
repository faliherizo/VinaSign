package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Incidents de sécurité de la console d'exploitation (VS-206).
 *
 * @param planCompromission adresse de publication interne du plan de compromission ; vide : le plan est cité par sa
 *                          section, sans lien
 * @param roles             rôles du référentiel des rôles qui ouvrent un incident
 */
@Validated
@ConfigurationProperties("vinasign.confiance.incidents")
public record IncidentProprietes(@NotNull String planCompromission, @NotEmpty Set<String> roles) {
}
