package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Stockage objet auto-hébergé à verrou d'objet (VS-193), retenu par {@code vinasign.enveloppes.stockage.adaptateur=s3-verrouille}.
 * Les clés d'accès viennent de l'environnement (coffre), jamais du dépôt. La liaison est faite pour toute l'application
 * (balayage des propriétés) : la validation n'a lieu que si l'adaptateur est retenu, par {@link #exiger()}.
 *
 * @param pointDeTerminaison adresse du service S3 du site (MinIO), répliqué vers l'autre site par le stockage lui-même
 * @param conservation durée pendant laquelle un objet ne peut être ni effacé ni remplacé
 */
@ConfigurationProperties("vinasign.enveloppes.stockage-verrouille")
public record StockageVerrouilleProprietes(URI pointDeTerminaison, String region, String compartiment, String identifiant,
                                           String secret, Duration conservation) {

    /** Refuse le démarrage en nommant chaque réglage manquant, sans jamais en recopier la valeur. */
    StockageVerrouilleProprietes exiger() {
        List<String> manquants = new ArrayList<>();
        if (pointDeTerminaison == null) {
            manquants.add("point-de-terminaison");
        }
        for (String[] r : new String[][] {{"region", region}, {"compartiment", compartiment}, {"identifiant", identifiant}, {"secret", secret}}) {
            if (r[1] == null || r[1].isBlank()) {
                manquants.add(r[0]);
            }
        }
        if (conservation == null) {
            manquants.add("conservation");
        }
        if (!manquants.isEmpty()) {
            throw new IllegalStateException("Stockage verrouillé : réglages manquants " + manquants + ".");
        }
        return this;
    }
}
