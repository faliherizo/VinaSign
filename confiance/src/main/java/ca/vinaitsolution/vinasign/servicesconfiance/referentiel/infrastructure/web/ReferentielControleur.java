package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ReponseErreur;
import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application.ConsulterReferentiel;
import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application.ReferentielInconnu;
import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.domain.ValeurReferentiel;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Référentiels du service pour la console d'exploitation, sur le connecteur interne seulement (mTLS). */
@RestController
public class ReferentielControleur {

    /** Valeur exposée : code, libellés par langue, attributs scalaires. */
    public record Valeur(String code, Map<String, String> libelles, Map<String, Object> attributs) {
        static Valeur de(ValeurReferentiel v) {
            return new Valeur(v.code(), Map.of("fr", v.libelles().fr(), "en", v.libelles().en()), v.attributs());
        }
    }

    private final ConsulterReferentiel consulter;

    public ReferentielControleur(ConsulterReferentiel consulter) {
        this.consulter = consulter;
    }

    @GetMapping("/interne/v1/referentiels/{type}")
    public List<Valeur> valeurs(@PathVariable String type) {
        return consulter.valeurs(type).stream().map(Valeur::de).toList();
    }

    @ExceptionHandler(ReferentielInconnu.class)
    ResponseEntity<Map<String, String>> inconnu(ReferentielInconnu e) {
        return ReponseErreur.de(HttpStatus.NOT_FOUND, ReponseErreur.INTROUVABLE, e.getMessage());
    }
}
