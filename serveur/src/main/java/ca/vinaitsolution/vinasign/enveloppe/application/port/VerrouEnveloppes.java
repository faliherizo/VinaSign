package ca.vinaitsolution.vinasign.enveloppe.application.port;

import ca.vinaitsolution.vinasign.enveloppe.domain.IdentifiantEnveloppe;

/**
 * Verrou d'une enveloppe jusqu'à la fin de la transaction (VS-130) : deux signataires d'un même ordre qui révisent le
 * document en même temps signent l'un après l'autre, chacun sur la dernière révision.
 */
public interface VerrouEnveloppes {

    void verrouiller(IdentifiantEnveloppe enveloppe);
}
