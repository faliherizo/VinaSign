package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Autorité d'enregistrement (VS-172) : profils ouverts aux demandes, par code d'AC en ligne. Aucun par défaut : sans
 * déclaration, toute demande est refusée.
 *
 * <p>Classe immuable plutôt qu'enregistrement, pour la même raison que {@code AutoriteProprietes} : PIT ne remplace pas
 * à chaud un enregistrement porteur de logique.
 */
@ConfigurationProperties("vinasign.confiance.enregistrement")
public final class EnregistrementProprietes {

    private final Map<String, Set<String>> admissibles;

    /** @param admissibles profils d'entité finale demandables, par AC */
    public EnregistrementProprietes(Map<String, Set<String>> admissibles) {
        this.admissibles = admissibles == null ? Map.of() : Map.copyOf(admissibles);
    }

    public Map<String, Set<String>> admissibles() {
        return admissibles;
    }
}
