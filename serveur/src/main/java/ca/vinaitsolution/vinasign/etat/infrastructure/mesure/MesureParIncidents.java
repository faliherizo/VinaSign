package ca.vinaitsolution.vinasign.etat.infrastructure.mesure;

import ca.vinaitsolution.vinasign.etat.application.port.Incidents;
import ca.vinaitsolution.vinasign.etat.application.port.MesureDisponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Disponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Incident;
import ca.vinaitsolution.vinasign.etat.domain.Intervalle;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.TypeReferentiel;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Disponibilité calculée à partir des incidents publiés (VS-124), adaptateur par défaut : est indisponible le temps couvert
 * par un incident dont l'impact porte l'attribut {@code indisponibilite} = {@code true} dans le référentiel impact-incident ;
 * un incident encore ouvert court jusqu'à la fin de la période. Ce n'est pas une sonde : une panne non publiée n'est pas
 * comptée, et la page le dit par le code de méthode. Avant le début de l'observation configuré, aucune donnée.
 */
public class MesureParIncidents implements MesureDisponibilite {

    public static final String METHODE = "incidents-publies";
    static final CodeReferentiel IMPACTS = new CodeReferentiel("impact-incident");

    private final Incidents incidents;
    private final Referentiels referentiels;
    private final Instant debutObservation;

    public MesureParIncidents(Incidents incidents, Referentiels referentiels, Instant debutObservation) {
        this.incidents = incidents;
        this.referentiels = referentiels;
        this.debutObservation = debutObservation;
    }

    @Override
    public String methode() {
        return METHODE;
    }

    @Override
    public Map<String, Disponibilite> mesurer(List<String> composants, Intervalle periode) {
        Intervalle observee = observee(periode);
        Set<String> indisponibles = impactsIndisponibles();
        List<Incident> retenus = incidents.depuis(observee.debut()).stream().filter(i -> indisponibles.contains(i.impact())).toList();
        Map<String, Disponibilite> mesures = new LinkedHashMap<>();
        for (String composant : composants) {
            mesures.put(composant, Disponibilite.sur(observee, retenus.stream().filter(i -> i.composants().contains(composant))
                    .map(i -> duree(i, observee.fin())).toList()));
        }
        return mesures;
    }

    /** Période demandée, raccourcie au début de l'observation ; nulle quand l'observation commence après sa fin. */
    private Intervalle observee(Intervalle periode) {
        Instant debut = periode.debut().isBefore(debutObservation) ? debutObservation : periode.debut();
        return new Intervalle(debut.isAfter(periode.fin()) ? periode.fin() : debut, periode.fin());
    }

    private static Intervalle duree(Incident incident, Instant fin) {
        Instant f = incident.fin() != null ? incident.fin() : fin;
        return new Intervalle(incident.debut(), f.isBefore(incident.debut()) ? incident.debut() : f);
    }

    /** Toutes les valeurs, retirées comprises : un impact retiré du référentiel compte encore pour les incidents passés. */
    private Set<String> impactsIndisponibles() {
        return referentiels.type(IMPACTS).map(TypeReferentiel::valeurs).orElse(List.of()).stream()
                .filter(v -> "true".equals(v.attributs().get("indisponibilite"))).map(v -> v.code().valeur()).collect(Collectors.toSet());
    }
}
