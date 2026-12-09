package ca.vinaitsolution.vinasign.signature.application.dto;

import java.time.Instant;
import java.util.List;

/**
 * Rapport de vérification (VS-036).
 *
 * @param integre  vrai si chaque signature est valide et que la dernière révision couvre tout le fichier
 * @param niveau   niveau ETSI atteint (PAdES-B-B, PAdES-B-T, PAdES-B-LTA, CAdES-B-B, CAdES-B-T), vide si aucune signature
 * @param surListeDeConfiance vrai si chaque signature est valide et remonte à une ancre de la liste de confiance VinaSign (VS-190) ;
 *                 un document intègre signé hors de la liste n'est pas sur la liste
 */
public record RapportVerification(boolean integre, String niveau, List<SignatureVerifiee> signatures, boolean surListeDeConfiance) {

    /**
     * @param horodatage     heure attestée par un jeton RFC 3161, s'il y en a un
     * @param ancreDeConfiance  vrai si le certificat du signataire (ou de la TSA) remonte à la liste de confiance VinaSign
     * @param indication     indication d'ETSI EN 319 102-1 (référentiel {@code indication-validation}) : total-passed,
     *                       total-failed ou indeterminate (VS-192)
     * @param sousIndication sous-indication (référentiel {@code sous-indication-validation}), absente si réussie
     */
    public record SignatureVerifiee(String signataire, boolean valide, Instant horodatage, boolean horodatageDeDocument,
                                    boolean ancreDeConfiance, String indication, String sousIndication) {
    }
}
