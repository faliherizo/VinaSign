package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.CertificatIntrouvable;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RechercherCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.FicheCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ReponseErreur;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Recherche d'un certificat par numéro de série pour la console d'exploitation (révocation, VS-174), sur le connecteur
 * interne seulement (mTLS). Le numéro est accepté tel qu'il figure au certificat (majuscules, « : »).
 */
@RestController
public class CertificatControleur {

    /** Certificat trouvé : {@code etat} valide, revoque, suspendu ou expire ; inconnu : {@code null}. */
    public record Certificat(String autorite, String numero, String profil, Instant debut, Instant fin, String etat,
                             Instant revoqueLe, String motif, String titulaire) {
        static Certificat de(RechercherCertificat.Trouve t) {
            FicheCertificat f = t.fiche();
            var r = f.revocation();
            return new Certificat(f.autorite(), f.numero().toString(16), f.profil(), f.debut(), f.fin(), t.statut().code(),
                    r.map(FicheCertificat.Revocation::le).orElse(null), r.map(FicheCertificat.Revocation::motif).orElse(null),
                    t.titulaire().orElse(null));
        }
    }

    private final RechercherCertificat rechercher;

    public CertificatControleur(RechercherCertificat rechercher) {
        this.rechercher = rechercher;
    }

    @GetMapping("/interne/v1/certificats/{numero}")
    public List<Certificat> rechercher(@PathVariable String numero) {
        return rechercher.rechercher(numero).stream().map(Certificat::de).toList();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> invalide(IllegalArgumentException e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, e.getMessage());
    }

    @ExceptionHandler(CertificatIntrouvable.class)
    ResponseEntity<Map<String, String>> introuvable(CertificatIntrouvable e) {
        return ReponseErreur.de(HttpStatus.NOT_FOUND, ReponseErreur.INTROUVABLE, e.getMessage());
    }
}
