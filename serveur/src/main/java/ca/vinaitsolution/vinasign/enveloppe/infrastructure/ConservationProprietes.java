package ca.vinaitsolution.vinasign.enveloppe.infrastructure;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Tâche de conservation (VS-112). Les durées elles-mêmes sont dans le référentiel {@code duree-conservation} ; ici, la
 * cadence de la tâche, la taille d'un lot et le délai avant de retenter un objet encore verrouillé.
 */
@Validated
@ConfigurationProperties("vinasign.conservation")
public record ConservationProprietes(@NotNull Duration intervalle, @Min(1) int lot, @NotNull Duration nouvelEssai) {
}
