package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * VinaSign Time (VS-160) : politique, module PKCS#11 et certificats, tous par l'environnement.
 *
 * @param politique                   OID de la politique de la TSA
 * @param algorithmes                 OID des condensés SHA-2 acceptés
 * @param exactitude                  exactitude déclarée dans les jetons
 * @param tolerance                   écart d'horloge maximal pour émettre (≤ exactitude)
 * @param horlogeNonSurveilleeToleree laboratoire seulement, sans chrony (VS-161)
 * @param modulePkcs11                fichier de configuration SunPKCS11 (bibliothèque, emplacement)
 * @param pin                         PIN de l'utilisateur du jeton
 * @param unites                      unités d'horodatage par code : étiquette de la clé, chaîne PEM (certificat, puis AC)
 * @param usageCle                    période d'usage d'une clé, depuis le début de validité de son certificat ; plus
 *                                    courte que cette validité (VS-162)
 * @param tailleMaximaleDemande       taille maximale d'une demande, en octets
 */
@Validated
@ConfigurationProperties("vinasign.confiance.horodatage")
public record HorodatageProprietes(@NotBlank String politique, @NotEmpty List<@NotBlank String> algorithmes,
                                   @NotNull Duration exactitude, @NotNull Duration tolerance, boolean horlogeNonSurveilleeToleree,
                                   @NotNull Path modulePkcs11, @NotBlank String pin, @NotEmpty Map<String, @Valid Unite> unites,
                                   @NotNull Duration usageCle, @Positive @Max(65536) int tailleMaximaleDemande) {

    /**
     * @param etiquette      étiquette de la clé dans le module
     * @param chaine         fichier PEM : certificat de l'unité, puis ses AC
     * @param emplacementCle libellé affiché par la supervision pour dire où est la clé (ex. « HSM site B, partition 4 ») ;
     *                       jamais la clé ni un PIN. Absent : {@value #EMPLACEMENT_NON_DECLARE}
     */
    public record Unite(@NotBlank String etiquette, @NotNull Path chaine, String emplacementCle) {

        public static final String EMPLACEMENT_NON_DECLARE = "Module PKCS#11 du site (emplacement non déclaré)";

        public Unite {
            emplacementCle = emplacementCle == null || emplacementCle.isBlank() ? EMPLACEMENT_NON_DECLARE : emplacementCle;
        }
    }

    /** Sans le PIN : rien de secret dans une trace ou un rapport d'erreur de liaison. */
    @Override
    public String toString() {
        return "HorodatageProprietes[politique=" + politique + ", unites=" + unites.keySet() + "]";
    }
}
