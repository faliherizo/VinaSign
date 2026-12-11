package ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;

/**
 * Vérification hors ligne d'un jeton RFC 3161 : {@code messageImprint} égal à l'empreinte attendue (SHA-256), signature
 * du jeton, certificat de la TSA chaîné à la hiérarchie Vina configurée à l'instant du jeton.
 */
public interface VerificationJeton {

    ControleJeton verifier(byte[] jeton, Empreinte attendue);
}
