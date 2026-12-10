package ca.vinaitsolution.vinasign.commun.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentiteSignataire;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import java.util.Optional;

/** Vérification d'identité réussie de la session du signataire, si elle est encore assez fraîche (VS-130). */
public interface IdentitesVerifiees {

    Optional<IdentiteVerifiee> fraiche(IdentiteSignataire signataire);
}
