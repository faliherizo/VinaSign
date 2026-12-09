package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import ca.vinaitsolution.vinasign.enveloppe.domain.VersionImmuable;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ObjectLockRetentionMode;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * VS-193 sur un vrai MinIO : un objet archivé ne se réécrit pas, ne s'efface pas avant son terme, même par la clé
 * d'administration du stockage, et un compartiment sans verrou d'objet est refusé au démarrage.
 */
@Testcontainers
class StockageS3VerrouilleTest {

    private static final String IDENTIFIANT = "essai-" + UUID.randomUUID().toString().substring(0, 8);
    private static final String SECRET = UUID.randomUUID().toString();
    /**
     * Figée, mais sur l'instant présent : MinIO compare l'échéance de rétention à sa propre horloge et refuse une date
     * passée. Une date écrite en dur fait échouer l'essai dès qu'elle est dépassée. Tronquée à la seconde, précision
     * de l'échéance rendue par S3.
     */
    private static final Clock HORLOGE = Clock.fixed(Instant.now().truncatedTo(ChronoUnit.SECONDS), ZoneOffset.UTC);

    /** Image minimale de MinIO (Chainguard) : point d'entrée {@code minio}, d'où la seule commande {@code server}. */
    @Container
    static final GenericContainer<?> MINIO = new GenericContainer<>("cgr.dev/chainguard/minio:latest").withExposedPorts(9000)
            .withEnv("MINIO_ROOT_USER", IDENTIFIANT).withEnv("MINIO_ROOT_PASSWORD", SECRET).withCommand("server", "/data")
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000));

    private static S3Client s3;

    private static StockageVerrouilleProprietes proprietes(String compartiment, Duration conservation) {
        return new StockageVerrouilleProprietes(URI.create("http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000)), "ca-qc-1",
                compartiment, IDENTIFIANT, SECRET, conservation);
    }

    private static String compartiment(boolean verrou) {
        String nom = "archive-" + UUID.randomUUID().toString().substring(0, 8);
        s3.createBucket(r -> r.bucket(nom).objectLockEnabledForBucket(verrou));
        return nom;
    }

    private static StockageDocuments stockage(String compartiment) {
        return new StockageVerrouilleConfiguration().stockageDocuments(proprietes(compartiment, Duration.ofDays(1)), HORLOGE);
    }

    @BeforeAll
    static void client() {
        s3 = StockageVerrouilleConfiguration.client(proprietes("x", Duration.ofDays(1)));
    }

    /** Le choix de l'adaptateur est une configuration : présent avec {@code s3-verrouille}, absent sinon. */
    @Test
    void l_adaptateur_n_est_retenu_que_par_la_configuration() {
        String nom = compartiment(true);
        var contexte = new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withUserConfiguration(StockageVerrouilleConfiguration.class).withBean(Clock.class, () -> HORLOGE);
        contexte.withPropertyValues("vinasign.enveloppes.stockage.adaptateur=s3-verrouille",
                "vinasign.enveloppes.stockage-verrouille.point-de-terminaison=" + proprietes(nom, Duration.ofDays(1)).pointDeTerminaison(),
                "vinasign.enveloppes.stockage-verrouille.region=ca-qc-1", "vinasign.enveloppes.stockage-verrouille.compartiment=" + nom,
                "vinasign.enveloppes.stockage-verrouille.identifiant=" + IDENTIFIANT, "vinasign.enveloppes.stockage-verrouille.secret=" + SECRET,
                "vinasign.enveloppes.stockage-verrouille.conservation=P1D")
                .run(c -> assertThat(c).getBean(StockageDocuments.class).isInstanceOf(StockageS3Verrouille.class));
        contexte.run(c -> assertThat(c).doesNotHaveBean(StockageDocuments.class));
    }

    @Test
    void un_objet_ecrit_se_relit_et_ne_se_reecrit_pas() {
        StockageDocuments stockage = stockage(compartiment(true));
        stockage.ecrire("enveloppes/a/archive.pdf", "contenu".getBytes());
        assertThat(stockage.lire("enveloppes/a/archive.pdf")).isEqualTo("contenu".getBytes());
        assertThatThrownBy(() -> stockage.ecrire("enveloppes/a/archive.pdf", "autre".getBytes())).isInstanceOf(VersionImmuable.class);
        assertThat(stockage.lire("enveloppes/a/archive.pdf")).isEqualTo("contenu".getBytes());
    }

    @Test
    void l_objet_est_verrouille_en_conformite_jusqu_au_terme_et_ne_s_efface_pas() {
        String nom = compartiment(true);
        stockage(nom).ecrire("archive.pdf", "preuve".getBytes());
        var retention = s3.getObjectRetention(r -> r.bucket(nom).key("archive.pdf")).retention();
        assertThat(retention.mode()).isEqualTo(ObjectLockRetentionMode.COMPLIANCE);
        assertThat(retention.retainUntilDate()).isEqualTo(HORLOGE.instant().plus(Duration.ofDays(1)));
        String version = s3.headObject(r -> r.bucket(nom).key("archive.pdf")).versionId();
        assertThatThrownBy(() -> s3.deleteObject(r -> r.bucket(nom).key("archive.pdf").versionId(version)))
                .as("effacement refusé, même avec la clé d'administration").isInstanceOf(S3Exception.class);
        assertThatThrownBy(() -> s3.deleteObject(r -> r.bucket(nom).key("archive.pdf").versionId(version).bypassGovernanceRetention(true)))
                .as("le mode de conformité ne se contourne pas").isInstanceOf(S3Exception.class);
        assertThat(stockage(nom).lire("archive.pdf")).isEqualTo("preuve".getBytes());
    }

    @Test
    void un_compartiment_sans_verrou_d_objet_est_refuse() {
        String nom = compartiment(false);
        assertThatThrownBy(() -> stockage(nom)).isInstanceOf(S3Exception.class);
    }

    /** MinIO répond 404 ; un autre fournisseur rend une configuration sans « Enabled » : refusée de même. */
    @Test
    @SuppressWarnings("unchecked")
    void une_configuration_de_verrou_inactive_est_refusee() {
        S3Client sansVerrou = org.mockito.Mockito.mock(S3Client.class);
        org.mockito.Mockito.when(sansVerrou.getObjectLockConfiguration(org.mockito.ArgumentMatchers.any(java.util.function.Consumer.class)))
                .thenReturn(software.amazon.awssdk.services.s3.model.GetObjectLockConfigurationResponse.builder()
                        .objectLockConfiguration(software.amazon.awssdk.services.s3.model.ObjectLockConfiguration.builder().build()).build());
        assertThatThrownBy(() -> new StockageS3Verrouille(sansVerrou, "archive", Duration.ofDays(1), HORLOGE))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("archive");
    }

    /** Certains stockages S3 répondent 409 plutôt que 412 à une écriture conditionnelle sur un objet existant. */
    @Test
    @SuppressWarnings("unchecked")
    void un_conflit_d_ecriture_est_une_version_immuable() {
        S3Client conflit = org.mockito.Mockito.mock(S3Client.class);
        org.mockito.Mockito.when(conflit.getObjectLockConfiguration(org.mockito.ArgumentMatchers.any(java.util.function.Consumer.class)))
                .thenReturn(software.amazon.awssdk.services.s3.model.GetObjectLockConfigurationResponse.builder()
                        .objectLockConfiguration(software.amazon.awssdk.services.s3.model.ObjectLockConfiguration.builder()
                                .objectLockEnabled(software.amazon.awssdk.services.s3.model.ObjectLockEnabled.ENABLED).build()).build());
        org.mockito.Mockito.when(conflit.putObject(org.mockito.ArgumentMatchers.any(java.util.function.Consumer.class),
                org.mockito.ArgumentMatchers.any(software.amazon.awssdk.core.sync.RequestBody.class)))
                .thenThrow(S3Exception.builder().statusCode(409).build());
        assertThatThrownBy(() -> new StockageS3Verrouille(conflit, "archive", Duration.ofDays(1), HORLOGE).ecrire("k", new byte[1]))
                .isInstanceOf(VersionImmuable.class);
    }

    /** Chaque réglage manquant est nommé ; aucune valeur, ni le secret, n'est recopiée dans le message. */
    @Test
    void des_reglages_manquants_refusent_le_demarrage_en_les_nommant() {
        assertThatThrownBy(() -> new StockageVerrouilleProprietes(null, " ", null, "", null, null).exiger())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Stockage verrouillé : réglages manquants [point-de-terminaison, region, compartiment, identifiant, secret, conservation].");
        var complet = proprietes("c", Duration.ofDays(1));
        assertThat(complet.exiger()).isSameAs(complet);
        assertThatThrownBy(() -> new StockageVerrouilleProprietes(complet.pointDeTerminaison(), "r", "c", "i", "s", null).exiger())
                .hasMessageContaining("[conservation]").hasMessageNotContaining(SECRET);
    }

    @Test
    void une_conservation_nulle_ou_negative_est_refusee() {
        String nom = compartiment(true);
        for (Duration d : new Duration[]{Duration.ZERO, Duration.ofDays(-1)}) {
            assertThatThrownBy(() -> new StockageS3Verrouille(s3, nom, d, HORLOGE)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void une_autre_erreur_du_stockage_n_est_pas_masquee() {
        StockageDocuments stockage = stockage(compartiment(true));
        assertThatThrownBy(() -> stockage.ecrire("x".repeat(1100), "contenu".getBytes()))
                .isInstanceOf(S3Exception.class).isNotInstanceOf(VersionImmuable.class);
    }
}
