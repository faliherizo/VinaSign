package ca.vinaitsolution.vinasign.confiance.infrastructure.web;

import ca.vinaitsolution.vinasign.commun.infrastructure.web.GestionErreurs;
import ca.vinaitsolution.vinasign.confiance.application.ConsulterAncresPubliees;
import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import ca.vinaitsolution.vinasign.confiance.domain.FichierPublie;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ancres de confiance de l'ICP Vina (VS-175), publiques : certificats d'AC et empreintes, CRL, politiques. Tout
 * destinataire d'un document signé doit pouvoir authentifier la racine sans compte ; rien n'y est propre à une
 * organisation. {@code publiees} est faux tant qu'aucun service de confiance n'est relié.
 */
@RestController
public class AncresDeConfianceController {

    /** Fichier téléchargeable : adresse absolue et taille en octets (absente si le service ne l'annonce pas). */
    public record VueFichier(String adresse, Long taille) {

        static VueFichier de(FichierPublie f) {
            return new VueFichier(f.adresse().toString(), f.taille().isPresent() ? f.taille().getAsLong() : null);
        }
    }

    /** Certificat d'AC : code, nom, empreinte SHA-256 (hexadécimal minuscule), fin de validité, fichier DER. */
    public record VueCertificat(String code, String nom, String empreinteSha256, Instant fin, VueFichier fichier) {
    }

    /** Liste de révocation d'une AC et sa prochaine mise à jour, si elle en annonce une. */
    public record VueRevocation(String autorite, Instant prochaineMiseAJour, VueFichier fichier) {
    }

    /** Document de politique : code (référentiel {@code politique-publiee}), version et date si attestées. */
    public record VuePolitique(String code, String version, LocalDate date, VueFichier fichier) {
    }

    /** Ancres publiées ; listes vides et {@code publiees} faux sans service de confiance relié. */
    public record VueAncres(boolean publiees, List<VueCertificat> certificats, List<VueRevocation> revocations,
                            List<VuePolitique> politiques) {

        static VueAncres de(AncresPubliees a) {
            return new VueAncres(true,
                    a.certificats().stream().map(c -> new VueCertificat(c.code().valeur(), c.nom(), c.empreinteSha256(), c.fin(),
                            VueFichier.de(c.fichier()))).toList(),
                    a.revocations().stream().map(r -> new VueRevocation(r.autorite().valeur(), r.prochaineMiseAJour().orElse(null),
                            VueFichier.de(r.fichier()))).toList(),
                    a.politiques().stream().map(p -> new VuePolitique(p.code().valeur(), p.version().orElse(null), p.date().orElse(null),
                            VueFichier.de(p.fichier()))).toList());
        }
    }

    private static final Logger journal = LoggerFactory.getLogger(AncresDeConfianceController.class);

    private final ConsulterAncresPubliees consulter;

    public AncresDeConfianceController(ConsulterAncresPubliees consulter) {
        this.consulter = consulter;
    }

    /** En cache public cinq minutes, comme la lecture côté serveur : une CRL ne change pas plus vite que sa période. */
    @GetMapping("/api/v1/trust-anchors")
    public ResponseEntity<VueAncres> consulter() {
        VueAncres vue = consulter.executer().map(VueAncres::de).orElseGet(() -> new VueAncres(false, List.of(), List.of(), List.of()));
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(vue);
    }

    /** Le service de confiance ne répond pas : la page le dit sans nommer d'adresse interne ; le détail reste au journal. */
    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail indisponible(IllegalStateException e) {
        journal.warn("Ancres de confiance indisponibles : {}", e.getMessage(), e);
        return GestionErreurs.probleme(HttpStatus.SERVICE_UNAVAILABLE, "ancres-indisponibles",
                "Les ancres de confiance sont momentanément indisponibles ; réessayer plus tard.");
    }
}
