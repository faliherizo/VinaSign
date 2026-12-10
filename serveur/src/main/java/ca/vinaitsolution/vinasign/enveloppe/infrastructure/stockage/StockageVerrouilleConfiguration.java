package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/** Archivage immuable auto-hébergé (VS-193), choisi par configuration à la place d'Azure Blob. */
@Configuration
@ConditionalOnProperty(name = "vinasign.enveloppes.stockage.adaptateur", havingValue = "s3-verrouille")
@EnableConfigurationProperties(StockageVerrouilleProprietes.class)
public class StockageVerrouilleConfiguration {

    /** Adressage par chemin : MinIO ne sert pas de sous-domaine par compartiment. */
    static S3Client client(StockageVerrouilleProprietes p) {
        return S3Client.builder().endpointOverride(p.pointDeTerminaison()).region(Region.of(p.region())).forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(p.identifiant(), p.secret())))
                .httpClientBuilder(UrlConnectionHttpClient.builder()).build();
    }

    /** Type concret : il sert aussi la suppression à l'échéance de conservation (VS-112). */
    @Bean
    StockageS3Verrouille stockageDocuments(StockageVerrouilleProprietes p, Clock horloge) {
        StockageVerrouilleProprietes exige = p.exiger();
        return new StockageS3Verrouille(client(exige), exige.compartiment(), exige.conservation(), horloge);
    }
}
