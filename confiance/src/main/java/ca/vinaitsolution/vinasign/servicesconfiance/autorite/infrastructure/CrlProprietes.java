package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.boot.context.properties.ConfigurationProperties;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueCrl;

/**
 * CRL des AC en ligne (VS-181) : une cadence par AC, et l'intervalle auquel chaque instance vérifie qu'une CRL est due.
 * L'intervalle reste court devant la période : une CRL n'est jamais en retard de plus d'un intervalle.
 *
 * <p>Classe immuable plutôt qu'enregistrement, pour la même raison qu'{@link AutoriteProprietes}.
 */
@ConfigurationProperties("vinasign.confiance.crl")
public final class CrlProprietes {

    private final Duration verification;
    private final Map<String, CadenceCrl> autorites;

    public CrlProprietes(Duration verification, Map<String, CadenceCrl> autorites) {
        if (verification == null || verification.isNegative() || verification.isZero()) {
            throw new IllegalArgumentException("Intervalle de vérification des CRL strictement positif.");
        }
        this.verification = verification;
        this.autorites = autorites == null ? Map.of() : Map.copyOf(autorites);
    }

    public Duration verification() {
        return verification;
    }

    public Map<String, CadenceCrl> autorites() {
        return autorites;
    }

    /**
     * @param enLigne codes des AC dont la clé est chargée
     * @throws IllegalStateException si une cadence vise une AC qui n'est pas en ligne : sa CRL ne pourrait être signée
     */
    public Map<String, PolitiqueCrl> politiques(Set<String> enLigne) {
        Set<String> inconnues = autorites.keySet().stream().filter(code -> !enLigne.contains(code))
                .collect(Collectors.toCollection(TreeSet::new));
        if (!inconnues.isEmpty()) {
            throw new IllegalStateException("Cadence de CRL pour des AC qui ne sont pas en ligne : " + inconnues + ".");
        }
        return autorites.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                e -> new PolitiqueCrl(e.getValue().periode(), e.getValue().validite())));
    }
}
