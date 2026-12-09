package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Surveillance de l'horloge de la TSA par chrony (VS-161).
 *
 * @param chronyc          chemin de chronyc ; vide : horloge non surveillée (laboratoire)
 * @param sourcesMinimales sources NTS retenues exigées (au moins trois)
 * @param releve           intervalle entre deux relevés
 * @param fraicheur        âge maximal du dernier relevé pour émettre
 * @param delaiCommande    délai de réponse de chronyc
 */
@Validated
@ConfigurationProperties("vinasign.confiance.horodatage.horloge")
public record HorlogeProprietes(String chronyc, @Min(3) int sourcesMinimales, @NotNull Duration releve,
                                @NotNull Duration fraicheur, @NotNull Duration delaiCommande) {
}
