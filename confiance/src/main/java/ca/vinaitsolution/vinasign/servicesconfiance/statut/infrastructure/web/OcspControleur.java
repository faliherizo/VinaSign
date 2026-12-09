package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.web;

import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.RoutePublique;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.RepondreOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.StatutProprietes;

/**
 * OCSP sur HTTP (RFC 6960 annexe A) : POST du DER, ou GET de son encodage base64 dans le chemin. Un chemin qui n'est pas
 * du base64 est traité comme une demande vide, donc malformée : la réponse reste celle du protocole.
 */
@RestController
public class OcspControleur {

    static final String DEMANDE = "application/ocsp-request";
    static final String REPONSE = "application/ocsp-response";
    private static final String RAISON = "Statut des certificats Vina (RFC 6960) : tout vérificateur interroge le répondeur sans authentification.";

    private final RepondreOcsp repondre;
    private final int tailleMaximale;

    public OcspControleur(RepondreOcsp repondre, StatutProprietes proprietes) {
        this.repondre = repondre;
        this.tailleMaximale = proprietes.tailleMaximaleDemande();
    }

    @PostMapping(path = "/ocsp", consumes = DEMANDE, produces = REPONSE)
    @RoutePublique(raison = RAISON)
    public ResponseEntity<byte[]> poster(HttpServletRequest requete) throws IOException {
        byte[] corps;
        try (InputStream flux = requete.getInputStream()) {
            corps = flux.readNBytes(tailleMaximale + 1);
        }
        if (corps.length > tailleMaximale) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }
        return reponse(repondre.repondre(corps));
    }

    @GetMapping(path = "/ocsp/{*encodee}", produces = REPONSE)
    @RoutePublique(raison = RAISON)
    public ResponseEntity<byte[]> lire(@PathVariable String encodee) {
        // Capture {*encodee} : le reste du chemin, barre oblique de tête comprise.
        String base64 = encodee.substring(1);
        if (base64.length() > tailleMaximale * 4 / 3 + 4) {
            return ResponseEntity.status(HttpStatus.URI_TOO_LONG).build();
        }
        byte[] demande;
        try {
            demande = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException pasDuBase64) {
            demande = new byte[0];
        }
        return reponse(repondre.repondre(demande));
    }

    private static ResponseEntity<byte[]> reponse(byte[] corps) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(REPONSE)).body(corps);
    }
}
