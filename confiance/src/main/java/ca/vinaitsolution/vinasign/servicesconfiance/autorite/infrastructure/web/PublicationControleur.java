package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.web;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterPublications;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.RoutePublique;

/** Ancres Vina publiées (VS-175) : certificats d'AC à l'adresse AIA, empreintes, documents de politique. */
@RestController
public class PublicationControleur {

    static final String CERTIFICAT = "application/pkix-cert";
    static final String PDF = "application/pdf";

    private final ConsulterPublications publications;

    public PublicationControleur(ConsulterPublications publications) {
        this.publications = publications;
    }

    /** Une AC publiée : code, sujet, empreinte SHA-256 du certificat, fin de validité, taille du DER en octets. */
    public record AcPubliee(String code, String sujet, String empreinteSha256, Instant fin, long taille) {
    }

    /** Un document de politique publié : code, version et date (absentes sans manifeste), SHA-256 et taille du PDF. */
    public record PolitiqueAnnoncee(String code, String version, LocalDate date, String empreinteSha256, long taille) {
    }

    @GetMapping(path = "/ac/{code}.cer", produces = CERTIFICAT)
    @RoutePublique(raison = "Certificats des AC Vina (RFC 5280, AIA caIssuers) : tout vérificateur construit le chemin sans authentification.")
    public ResponseEntity<byte[]> certificat(@PathVariable String code) {
        return ResponseEntity.of(publications.certificat(code));
    }

    @GetMapping(path = "/ac/empreintes", produces = "application/json")
    @RoutePublique(raison = "Empreintes des AC Vina : un client les compare avant d'installer la racine.")
    public List<AcPubliee> empreintes() {
        return publications.certificatsAc().stream()
                .map(c -> new AcPubliee(c.code(), c.sujet(), c.empreinte(), c.fin(), c.der().length)).toList();
    }

    @GetMapping(path = "/politiques", produces = "application/json")
    @RoutePublique(raison = "Inventaire des politiques publiées : la page publique des ancres en donne la version avant le téléchargement.")
    public List<PolitiqueAnnoncee> politiques() {
        return publications.politiques().stream().map(p -> new PolitiqueAnnoncee(p.code(), p.version().orElse(null),
                p.date().orElse(null), p.empreinteSha256(), p.taille())).toList();
    }

    @GetMapping(path = "/politiques/{code}.pdf", produces = PDF)
    @RoutePublique(raison = "Politiques de certification et d'horodatage publiées (RFC 3647, ETSI EN 319 421).")
    public ResponseEntity<byte[]> politique(@PathVariable String code) {
        return ResponseEntity.of(publications.politique(code));
    }
}
