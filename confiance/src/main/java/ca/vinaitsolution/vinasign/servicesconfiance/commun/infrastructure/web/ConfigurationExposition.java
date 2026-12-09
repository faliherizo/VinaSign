package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Exposition du service : port du connecteur public (0 : choisi par le système, en test) et noms communs (CN) des
 * certificats clients admis sur le connecteur interne. Liste vide refusée au démarrage : refus par défaut, jamais
 * « tout client signé par l'AC ».
 */
@Validated
@ConfigurationProperties("vinasign.confiance.exposition")
public record ConfigurationExposition(
        @NotNull @PositiveOrZero @Max(65535) Integer portPublic,
        @NotEmpty List<@NotBlank String> clientsAutorises) {

    public ConfigurationExposition {
        clientsAutorises = clientsAutorises == null ? null : List.copyOf(clientsAutorises);
    }
}
