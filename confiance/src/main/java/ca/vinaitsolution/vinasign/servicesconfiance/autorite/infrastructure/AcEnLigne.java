package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.nio.file.Path;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * AC en ligne de {@link AutoriteProprietes}. Enregistrement de premier niveau : PIT ne sait pas remplacer à chaud un
 * enregistrement imbriqué dans un autre (attributs NestHost et Record). Les adresses de sa CRL et de son certificat,
 * portées par les certificats qu'elle émet, dérivent de l'adresse publique (VS-175) : elles ne se déclarent pas ici.
 *
 * @param etiquette  étiquette de la clé de l'AC dans le module
 * @param certificat fichier PEM : certificat de l'AC en premier
 * @param condensat  SHA-256, SHA-384 ou SHA-512
 */
public record AcEnLigne(@NotBlank String etiquette, @NotNull Path certificat, @NotBlank String condensat) {
}
