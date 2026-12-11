package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.RoutePublique;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.Horodater;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.MesureLatences;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.HorodatageProprietes;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * VinaSign Time, RFC 3161 sur HTTP (RFC 3161 § 3.4). Le corps est lu borné : une demande fait quelques centaines d'octets.
 * Le traitement de chaque demande lue est mesuré pour la supervision (p95 et volume, VS-164).
 */
@RestController
public class TsaControleur {

    static final String DEMANDE = "application/timestamp-query";
    static final String REPONSE = "application/timestamp-reply";

    private final Horodater horodater;
    private final int tailleMaximale;
    private final MesureLatences latences;

    public TsaControleur(Horodater horodater, HorodatageProprietes proprietes, MesureLatences latences) {
        this.horodater = horodater;
        this.tailleMaximale = proprietes.tailleMaximaleDemande();
        this.latences = latences;
    }

    @PostMapping(path = "/tsa", consumes = DEMANDE, produces = REPONSE)
    @RoutePublique(raison = "Horodatage RFC 3161 : les outils de signature (pyHanko, Acrobat, openssl) appellent la TSA sans authentification.")
    public ResponseEntity<byte[]> horodater(HttpServletRequest requete) throws IOException {
        byte[] corps;
        try (InputStream flux = requete.getInputStream()) {
            corps = flux.readNBytes(tailleMaximale + 1);
        }
        if (corps.length > tailleMaximale) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(REPONSE)).body(latences.mesurer(() -> horodater.repondre(corps)));
    }
}
