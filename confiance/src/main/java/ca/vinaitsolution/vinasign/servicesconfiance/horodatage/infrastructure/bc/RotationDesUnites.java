package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.DemandeHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ParcUnites;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Plusieurs unités d'horodatage, chacune sa clé et son certificat (VS-162) : chaque jeton est signé par l'unité dont la
 * période d'usage couvre son instant. Hors de toute période, aucun jeton n'est signé ({@code systemFailure}).
 * Lecture des demandes et refus ne dépendent d'aucune clé : la première unité les rend.
 */
public class RotationDesUnites implements ProtocoleHorodatage {

    private final Map<String, ProtocoleRfc3161> unites;
    private final ProtocoleRfc3161 premiere;
    private final ParcUnites parc;

    public RotationDesUnites(Map<String, ProtocoleRfc3161> unites, Duration usage) {
        this.unites = new LinkedHashMap<>(unites);
        this.parc = new ParcUnites(this.unites.entrySet().stream().map(u -> u.getValue().periode(u.getKey(), usage)).toList());
        this.premiere = this.unites.values().iterator().next();
    }

    @Override
    public DemandeHorodatage lire(byte[] corps) {
        return premiere.lire(corps);
    }

    @Override
    public byte[] emettre(DemandeHorodatage demande, BigInteger numeroSerie, Instant instant) {
        var active = parc.active(instant).orElseThrow(() -> new JetonImpossible(
                new IllegalStateException("Aucune unité d'horodatage en période d'usage.")));
        return unites.get(active.unite()).emettre(demande, numeroSerie, instant);
    }

    @Override
    public byte[] refuser(MotifRefus motif) {
        return premiere.refuser(motif);
    }
}
