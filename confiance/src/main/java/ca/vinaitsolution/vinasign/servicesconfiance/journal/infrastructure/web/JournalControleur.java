package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Journal des opérations de confiance, sur le connecteur interne seulement (mTLS). L'export porte de quoi le vérifier
 * sans VinaSign : l'algorithme et la forme canonique de chaque entrée.
 */
@RestController
@RequestMapping("/interne/v1/journal")
public class JournalControleur {

    static final String FORMAT = "vinasign-journal-confiance/1";
    static final String FORME_CANONIQUE = "rang|microsecondes depuis l'époque Unix|operation|acteur|objet|details|precedente";

    private final ConsulterJournal consulter;

    public JournalControleur(ConsulterJournal consulter) {
        this.consulter = consulter;
    }

    public record EntreeExportee(long rang, String instant, String operation, String acteur, String objet,
                                 Map<String, String> details, String precedente, String empreinte) {
        static EntreeExportee de(Entree e) {
            return new EntreeExportee(e.rang(), e.instant().toString(), e.operation().valeur(), e.acteur().valeur(),
                    e.objet().valeur(), e.details().attributs(), e.precedente().hex(), e.empreinte().hex());
        }
    }

    public record Verification(boolean integre, long entrees, Long rupture, String tete) {
        static Verification de(VerificationChaine v) {
            return new Verification(v.integre(), v.entrees(), v.rupture().isPresent() ? v.rupture().getAsLong() : null, v.tete().hex());
        }
    }

    public record Export(String format, String algorithme, String formeCanonique, String origine, List<EntreeExportee> entrees,
                         Verification verification) {}

    @GetMapping
    public Export exporter(@RequestParam(defaultValue = "1") long depuis, @RequestParam(defaultValue = "100") int limite) {
        ConsulterJournal.Extrait extrait = consulter.extrait(depuis, limite);
        return new Export(FORMAT, "SHA-256", FORME_CANONIQUE, "0".repeat(64),
                extrait.entrees().stream().map(EntreeExportee::de).toList(), Verification.de(extrait.verification()));
    }

    @GetMapping("/verification")
    public Verification verifier() {
        return Verification.de(consulter.verifierTout());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> parametresInvalides(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("erreur", e.getMessage()));
    }
}
