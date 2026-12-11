package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Transitions du statut d'un certificat (VS-174), d'après la valeur CRLReason actuelle (absente : en vigueur).
 * <ul>
 * <li>suspendre (certificateHold) : un certificat en vigueur seulement ;</li>
 * <li>lever la suspension : un certificat suspendu seulement (il quitte la CRL, RFC 5280 § 5.3.1 removeFromCRL) ;</li>
 * <li>révoquer : un certificat en vigueur ou suspendu, jamais déjà révoqué — une révocation est définitive. Le motif
 * de suspension n'est pas un motif de révocation.</li>
 * </ul>
 * Une date de compromission présumée accompagne un motif qui l'exige, et lui seulement ; elle n'est jamais future.
 */
public final class PolitiqueRevocation {

    /** CRLReason certificateHold (RFC 5280 § 5.3.1). */
    public static final int SUSPENSION = 6;

    private PolitiqueRevocation() {
    }

    public static void exigerRevocable(OptionalInt actuel, MotifRevocation motif) {
        if (motif.estUneSuspension()) {
            throw new RevocationRefusee("La suspension n'est pas un motif de révocation : suspendre le certificat.");
        }
        if (actuel.isPresent() && actuel.getAsInt() != SUSPENSION) {
            throw new RevocationRefusee("Certificat déjà révoqué : une révocation est définitive.");
        }
    }

    public static void exigerSuspendable(OptionalInt actuel) {
        if (actuel.isPresent()) {
            throw new RevocationRefusee("Seul un certificat en vigueur peut être suspendu.");
        }
    }

    public static void exigerSuspendu(OptionalInt actuel) {
        if (actuel.isEmpty() || actuel.getAsInt() != SUSPENSION) {
            throw new RevocationRefusee("Le certificat n'est pas suspendu.");
        }
    }

    public static void exigerDateCompromission(MotifRevocation motif, Optional<Instant> date, Instant maintenant) {
        if (motif.exigeDateCompromission() && date.isEmpty()) {
            throw new RevocationRefusee("Ce motif exige la date de compromission présumée.");
        }
        if (!motif.exigeDateCompromission() && date.isPresent()) {
            throw new RevocationRefusee("Une date de compromission n'est admise que pour un motif qui l'exige.");
        }
        if (date.filter(d -> d.isAfter(maintenant)).isPresent()) {
            throw new RevocationRefusee("La date de compromission présumée ne peut pas être dans le futur.");
        }
    }
}
