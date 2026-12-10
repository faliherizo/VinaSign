package ca.vinaitsolution.vinasign.enveloppe.application.port;

import ca.vinaitsolution.vinasign.enveloppe.domain.EvenementEnveloppe;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Conservation des renseignements personnels (VS-112), toutes organisations confondues : seule la tâche de
 * pseudonymisation s'en sert, au nom d'aucune organisation. Les durées viennent du référentiel {@code duree-conservation}.
 */
public interface ConservationEnveloppes {

    /** Enveloppes arrivées à un état final depuis plus que leur durée de conservation. */
    List<EnveloppeEchue> echues(Instant maintenant, int limite);

    /**
     * Efface les renseignements personnels de l'enveloppe, consigne l'événement au journal et met ses objets en file de
     * suppression, d'un seul tenant. Faux si l'enveloppe n'était plus à pseudonymiser.
     */
    boolean pseudonymiser(EvenementEnveloppe evenement);

    /** Objets en file dont l'essai est dû. */
    List<String> objetsDus(Instant maintenant, int limite);

    void objetSupprime(String cle);

    void reporter(String cle, Instant prochainEssai);

    record EnveloppeEchue(UUID enveloppe, UUID organisation) {
    }
}
