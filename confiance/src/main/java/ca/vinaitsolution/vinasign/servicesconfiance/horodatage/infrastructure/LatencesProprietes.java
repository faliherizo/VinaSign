package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Mesure des latences de la TSA pour la supervision (VS-164).
 *
 * @param fenetre  fenêtre glissante du p95 et du volume (PT1H par défaut)
 * @param capacite latences gardées en mémoire pour le p95 : 16 octets chacune
 */
@Validated
@ConfigurationProperties("vinasign.confiance.horodatage.latences")
public record LatencesProprietes(@NotNull Duration fenetre, @Positive @Max(1_000_000) int capacite) {
}
