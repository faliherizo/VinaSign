package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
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
public class StockageS3Verrouille implements StockageDocuments {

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
}
