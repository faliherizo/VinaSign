package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.enveloppe.application.port.SuppressionDocuments;
import com.azure.core.http.HttpResponse;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.models.BlobStorageException;
import com.azure.storage.blob.models.DeleteSnapshotsOptionType;
import org.junit.jupiter.api.Test;

/**
 * Suppression à l'échéance de conservation (VS-112) : instantanés compris ; une politique d'immuabilité active (409) est
 * un verrou à retenter, toute autre erreur remonte. La suppression réelle dans Azurite est éprouvée par le scénario BDD.
 */
class StockageAzureBlobTest {

    private final BlobContainerClient conteneur = mock(BlobContainerClient.class);
    private final BlobClient blob = mock(BlobClient.class);
    private final StockageAzureBlob stockage = new StockageAzureBlob(conteneur);

    StockageAzureBlobTest() {
        when(conteneur.getBlobClient("cle")).thenReturn(blob);
    }

    @Test
    void la_suppression_emporte_les_instantanes() {
        stockage.supprimer("cle");
        verify(blob).deleteIfExistsWithResponse(eq(DeleteSnapshotsOptionType.INCLUDE), isNull(), isNull(), isNull());
    }

    @Test
    void une_politique_d_immuabilite_active_est_un_verrou() {
        BlobStorageException refus = erreur(409);
        when(blob.deleteIfExistsWithResponse(any(), any(), any(), any())).thenThrow(refus);
        assertThatThrownBy(() -> stockage.supprimer("cle")).isInstanceOf(SuppressionDocuments.ObjetVerrouille.class)
                .hasMessageContaining("cle");
    }

    @Test
    void une_autre_erreur_remonte_telle_quelle() {
        BlobStorageException refus = erreur(503);
        when(blob.deleteIfExistsWithResponse(any(), any(), any(), any())).thenThrow(refus);
        assertThatThrownBy(() -> stockage.supprimer("cle")).isInstanceOf(BlobStorageException.class)
                .isNotInstanceOf(SuppressionDocuments.ObjetVerrouille.class);
    }

    private static BlobStorageException erreur(int statut) {
        HttpResponse reponse = mock(HttpResponse.class);
        when(reponse.getStatusCode()).thenReturn(statut);
        return new BlobStorageException("refus", reponse, null);
    }
}
