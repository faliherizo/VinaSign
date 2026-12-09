package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Émission individuelle sur identité vérifiée (VS-173, VS-ADR-012). Aucun profil ni niveau d'assurance par défaut :
 * sans déclaration, toute émission est refusée.
 *
 * <p>Classe immuable plutôt qu'enregistrement, pour la même raison que {@link EnregistrementProprietes}.
 */
@ConfigurationProperties("vinasign.confiance.enregistrement.individuel")
public final class EmissionIndividuelleProprietes {

    private final Map<String, Set<String>> admissibles;
    private final Set<String> assurances;
    private final Duration fraicheur;
    private final Duration validiteMaximale;

    /**
     * @param admissibles      profils émis sur identité vérifiée, par AC
     * @param assurances       niveaux d'assurance acceptés
     * @param fraicheur        ancienneté maximale de la vérification d'identité
     * @param validiteMaximale validité au-delà de laquelle un profil individuel refuse le démarrage
     */
    public EmissionIndividuelleProprietes(Map<String, Set<String>> admissibles, Set<String> assurances,
                                          @DefaultValue("PT15M") Duration fraicheur, @DefaultValue("PT1H") Duration validiteMaximale) {
        this.admissibles = admissibles == null ? Map.of() : Map.copyOf(admissibles);
        this.assurances = assurances == null ? Set.of() : Set.copyOf(assurances);
        this.fraicheur = fraicheur;
        this.validiteMaximale = validiteMaximale;
    }

    public Map<String, Set<String>> admissibles() {
        return admissibles;
    }

    public Set<String> assurances() {
        return assurances;
    }

    public Duration fraicheur() {
        return fraicheur;
    }

    public Duration validiteMaximale() {
        return validiteMaximale;
    }
}
