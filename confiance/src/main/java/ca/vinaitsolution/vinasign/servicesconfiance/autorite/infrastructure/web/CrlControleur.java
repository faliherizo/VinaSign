package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.web;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.LireCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.RoutePublique;

/** CRL courante d'une AC en ligne, à l'adresse que portent ses certificats (point de distribution). */
@RestController
public class CrlControleur {

    static final String CRL = "application/pkix-crl";

    private final LireCrl lire;

    public CrlControleur(LireCrl lire) {
        this.lire = lire;
    }

    @GetMapping(path = "/crl/{autorite}.crl", produces = CRL)
    @RoutePublique(raison = "Listes de révocation des AC Vina (RFC 5280) : tout vérificateur les télécharge sans authentification.")
    public ResponseEntity<byte[]> lire(@PathVariable String autorite) {
        // Pas de mise en cache au-delà d'une période : une révocation doit paraître dès la CRL suivante.
        return lire.courante(autorite)
                .map(der -> ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(der))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
