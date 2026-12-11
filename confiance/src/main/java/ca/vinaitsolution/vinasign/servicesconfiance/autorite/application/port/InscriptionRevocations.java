package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ChangementStatut;
import java.math.BigInteger;
import java.util.OptionalInt;

/**
 * Écriture du statut au registre des certificats (VS-174). Chaque écriture est conditionnée par le statut lu avant la
 * décision : de deux décisions concurrentes, une seule passe, l'autre reçoit {@link StatutModifieEntreTemps}.
 */
public interface InscriptionRevocations {

    /** @param attendu valeur CRLReason actuelle (absente : en vigueur) */
    void inscrire(String autorite, BigInteger numero, ChangementStatut changement, OptionalInt attendu);

    /** Retire la suspension : le certificat revient en vigueur. */
    void lever(String autorite, BigInteger numero);

    final class StatutModifieEntreTemps extends IllegalStateException {
        public StatutModifieEntreTemps() {
            super("Statut du certificat modifié entre-temps : relire et décider de nouveau.");
        }
    }
}
