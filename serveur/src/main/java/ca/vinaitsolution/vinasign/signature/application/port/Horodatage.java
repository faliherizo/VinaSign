package ca.vinaitsolution.vinasign.signature.application.port;

import java.time.Instant;

/** Autorité d'horodatage de la plateforme : VinaSign Time sur ses deux sites (VS-163). */
public interface Horodatage {

    /** Jeton RFC 3161 (DER), heure attestée et numéro de série en hexadécimal. */
    record Jeton(byte[] der, Instant horodatage, String numeroSerie) {
    }

    /** {@code IllegalStateException} si aucune autorité ne répond. */
    Jeton horodater(byte[] empreinteSha256);
}
