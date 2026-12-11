package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Journal des opérations de confiance (VS-155).
 *
 * @param taillePage           entrées lues par page, et au plus par export (lu ou déposé)
 * @param tailleMaximaleExport taille maximale d'un export déposé pour vérification, en octets
 * @param ancrage              ancrage périodique de la tête par un jeton VinaSign Time
 */
@Validated
@ConfigurationProperties("vinasign.confiance.journal")
public record JournalProprietes(@Positive int taillePage, @Positive int tailleMaximaleExport, @NotNull @Valid Ancrage ancrage) {

    /**
     * @param periode temps entre deux ancrages ; rien n'est ancré si la tête n'a pas bougé
     * @param premier délai avant le premier ancrage après le démarrage
     */
    public record Ancrage(@NotNull Duration periode, @NotNull Duration premier) {
    }
}
