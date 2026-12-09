package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure;

import java.nio.file.Path;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Délégué OCSP d'une AC, tel que la configuration le décrit.
 *
 * @param etiquette étiquette de la clé du délégué dans le module
 * @param chaine    fichier PEM : certificat du délégué, puis celui de l'AC qui l'a émis
 */
public record RepondeurConfigure(@NotBlank String etiquette, @NotNull Path chaine) {
}
