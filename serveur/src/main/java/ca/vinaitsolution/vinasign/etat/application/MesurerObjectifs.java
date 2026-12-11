package ca.vinaitsolution.vinasign.etat.application;

import ca.vinaitsolution.vinasign.etat.application.dto.VueEtat;
import ca.vinaitsolution.vinasign.etat.application.port.MesureDisponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Disponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Intervalle;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.TypeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Disponibilité mesurée publiée à côté des cibles (VS-124). Un objectif du référentiel {@code objectif-service} se mesure
 * quand ses attributs le disent : {@code indicateur} = {@code disponibilite}, {@code periode} (durée ISO 8601, ex. P30D)
 * et {@code cible} numérique. Les autres objectifs sont publiés sans mesure : la page dit « non mesuré » plutôt que
 * d'inventer un chiffre.
 */
public class MesurerObjectifs {

    static final CodeReferentiel OBJECTIFS = new CodeReferentiel("objectif-service");
    static final String INDICATEUR = "indicateur";
    static final String DISPONIBILITE = "disponibilite";

    private final Referentiels referentiels;
    private final MesureDisponibilite mesure;

    public MesurerObjectifs(Referentiels referentiels, MesureDisponibilite mesure) {
        this.referentiels = referentiels;
        this.mesure = mesure;
    }

    /** Une mesure par objectif mesurable et par composant, sur la période de l'objectif qui finit maintenant. */
    public List<VueEtat.VueMesure> mesurer(List<String> composants, Instant maintenant) {
        List<VueEtat.VueMesure> mesures = new ArrayList<>();
        for (ValeurReferentiel objectif : objectifs()) {
            Optional<Duration> periode = periode(objectif);
            Optional<BigDecimal> cible = cible(objectif);
            if (periode.isPresent() && cible.isPresent()) {
                mesures.addAll(mesurer(objectif, composants, new Intervalle(maintenant.minus(periode.get()), maintenant), cible.get()));
            }
        }
        return List.copyOf(mesures);
    }

    private List<VueEtat.VueMesure> mesurer(ValeurReferentiel objectif, List<String> composants, Intervalle periode, BigDecimal cible) {
        Map<String, Disponibilite> parComposant = mesure.mesurer(composants, periode);
        String duree = objectif.attributs().get("periode");
        return composants.stream().filter(parComposant::containsKey).map(c -> {
            Disponibilite d = parComposant.get(c);
            return new VueEtat.VueMesure(objectif.code().valeur(), c, duree, mesure.methode(), d.periode().debut(), d.periode().fin(),
                    d.pourcentage().orElse(null), d.atteint(cible).orElse(null));
        }).toList();
    }

    private List<ValeurReferentiel> objectifs() {
        return referentiels.type(OBJECTIFS).map(TypeReferentiel::valeursActives).orElse(List.of()).stream()
                .filter(o -> DISPONIBILITE.equals(o.attributs().get(INDICATEUR))).toList();
    }

    /** Période de l'objectif ; absente si l'attribut manque, est illisible ou n'est pas strictement positif. */
    private static Optional<Duration> periode(ValeurReferentiel objectif) {
        try {
            return Optional.ofNullable(objectif.attributs().get("periode")).map(Duration::parse).filter(d -> d.isPositive());
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static Optional<BigDecimal> cible(ValeurReferentiel objectif) {
        try {
            return Optional.ofNullable(objectif.attributs().get("cible")).map(BigDecimal::new);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
