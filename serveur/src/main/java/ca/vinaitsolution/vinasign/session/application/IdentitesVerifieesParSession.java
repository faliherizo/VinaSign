package ca.vinaitsolution.vinasign.session.application;

import ca.vinaitsolution.vinasign.commun.application.port.IdentitesVerifiees;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteSignataire;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import ca.vinaitsolution.vinasign.session.application.port.VerificationsIdentite;
import ca.vinaitsolution.vinasign.session.domain.VerificationIdentite;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

/**
 * Vérification d'identité retenue pour un certificat personnel (VS-130) : la dernière réussie de la session du
 * signataire, conclue depuis au plus {@code fraicheur}. L'AC refuse une attestation plus ancienne (VS-173) ; la refuser
 * ici évite de générer une clé pour rien et donne au signataire un motif clair.
 */
public class IdentitesVerifieesParSession implements IdentitesVerifiees {

    private final VerificationsIdentite verifications;
    private final Clock horloge;
    private final Duration fraicheur;

    public IdentitesVerifieesParSession(VerificationsIdentite verifications, Clock horloge, Duration fraicheur) {
        this.verifications = verifications;
        this.horloge = horloge;
        this.fraicheur = fraicheur;
    }

    @Override
    public Optional<IdentiteVerifiee> fraiche(IdentiteSignataire signataire) {
        return verifications.derniereReussie(signataire.session())
                .filter(v -> v.signataire().equals(signataire.signataire()))
                .filter(v -> v.fin() != null && !v.fin().plus(fraicheur).isBefore(horloge.instant()))
                // Sans méthode ni assurance, l'AC n'a rien à attester : la vérification ne suffit pas à émettre.
                .filter(v -> v.methode() != null && v.assurance() != null)
                .map(IdentitesVerifieesParSession::attestation);
    }

    private static IdentiteVerifiee attestation(VerificationIdentite v) {
        return new IdentiteVerifiee(v.fournisseur(), v.methode(), v.assurance(), v.reference(), v.fin());
    }
}
