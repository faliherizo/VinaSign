package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import ca.vinaitsolution.vinasign.enveloppe.application.port.SuppressionDocuments;
import ca.vinaitsolution.vinasign.enveloppe.domain.VersionImmuable;
import java.time.Clock;
import java.time.Duration;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ObjectLockEnabled;
import software.amazon.awssdk.services.s3.model.ObjectLockMode;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Archivage immuable auto-hébergé (VS-193) : stockage objet compatible S3 (MinIO) dont le compartiment porte le verrou
 * d'objet. Chaque objet est écrit en mode de conformité avec une date de conservation : ni l'application, ni un
 * administrateur du stockage ne peuvent l'effacer ou le remplacer avant cette date (WORM). L'écriture exige en plus
 * l'absence de l'objet ({@code If-None-Match: *}), comme pour Azure Blob : un objet écrit ne se réécrit jamais (VS-022).
 */
public class StockageS3Verrouille implements StockageDocuments, SuppressionDocuments {

    private static final int PRECONDITION_ECHOUEE = 412;
    private static final int CONFLIT = 409;

    private final S3Client s3;
    private final String compartiment;
    private final Duration conservation;
    private final Clock horloge;

    /** Refuse un compartiment sans verrou d'objet : sans lui, l'archive ne serait pas immuable. */
    public StockageS3Verrouille(S3Client s3, String compartiment, Duration conservation, Clock horloge) {
        if (conservation.isNegative() || conservation.isZero()) {
            throw new IllegalArgumentException("La durée de conservation doit être positive.");
        }
        this.s3 = s3;
        this.compartiment = compartiment;
        this.conservation = conservation;
        this.horloge = horloge;
        if (!ObjectLockEnabled.ENABLED.equals(s3.getObjectLockConfiguration(r -> r.bucket(compartiment)).objectLockConfiguration().objectLockEnabled())) {
            throw new IllegalStateException("Le compartiment " + compartiment + " n'a pas de verrou d'objet.");
        }
    }

    @Override
    public void ecrire(String cle, byte[] contenu) {
        try {
            s3.putObject(r -> r.bucket(compartiment).key(cle).ifNoneMatch("*").objectLockMode(ObjectLockMode.COMPLIANCE)
                    .objectLockRetainUntilDate(horloge.instant().plus(conservation)), RequestBody.fromBytes(contenu));
        } catch (S3Exception e) {
            if (e.statusCode() == PRECONDITION_ECHOUEE || e.statusCode() == CONFLIT) {
                throw new VersionImmuable();
            }
            throw e;
        }
    }

    @Override
    public byte[] lire(String cle) {
        return s3.getObjectAsBytes(r -> r.bucket(compartiment).key(cle)).asByteArray();
    }

    /**
     * Chaque version et chaque marqueur de suppression de la clé : supprimer sans version ne poserait qu'un marqueur et
     * laisserait le contenu. Une version encore sous verrou de conformité est refusée (403) : à retenter après sa levée.
     */
    @Override
    public void supprimer(String cle) {
        var versions = s3.listObjectVersions(r -> r.bucket(compartiment).prefix(cle));
        var identifiants = java.util.stream.Stream.concat(
                versions.versions().stream().filter(v -> cle.equals(v.key())).map(v -> v.versionId()),
                versions.deleteMarkers().stream().filter(m -> cle.equals(m.key())).map(m -> m.versionId())).toList();
        for (String version : identifiants) {
            try {
                s3.deleteObject(r -> r.bucket(compartiment).key(cle).versionId(version));
            } catch (S3Exception e) {
                if (encoreRetenue(cle, version)) {
                    throw new ObjetVerrouille(cle, e);
                }
                throw e;
            }
        }
    }

    /**
     * Les fournisseurs ne refusent pas un objet verrouillé avec le même code (AWS : 403, MinIO : 400) : c'est la
     * rétention de la version elle-même qui dit si le refus vient du verrou.
     */
    private boolean encoreRetenue(String cle, String version) {
        var retention = s3.getObjectRetention(r -> r.bucket(compartiment).key(cle).versionId(version)).retention();
        return retention != null && retention.retainUntilDate() != null && retention.retainUntilDate().isAfter(horloge.instant());
    }
}
