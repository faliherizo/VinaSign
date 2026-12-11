package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ReponseErreur;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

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

    /**
     * Vérification complète et dernier ancrage. L'ancrage de la tête par un jeton VinaSign Time n'existe pas encore
     * (VS-155) : {@code dernierAncrage} reste nul plutôt que d'annoncer une preuve qui n'a pas été faite. Forme distincte
     * de la vérification de l'export, qui ne change pas.
     */
    public record Integrite(boolean integre, long entrees, Long rupture, String tete, Instant dernierAncrage) {
        static Integrite de(VerificationChaine v) {
            Verification verification = Verification.de(v);
            return new Integrite(verification.integre(), verification.entrees(), verification.rupture(), verification.tete(), null);
        }
    }

    /**
     * Filtres de la console, tels que reçus : {@code du} et {@code au} en jours ISO ({@code AAAA-MM-JJ}, UTC, {@code au}
     * inclus), {@code avant} curseur de rang exclusif, {@code limite} de 1 à 200 (50 par défaut).
     */
    public record Filtres(String operation, String du, String au, String avant, String limite) {
        RechercheJournal recherche() {
            int nombre = limite == null ? RechercheJournal.LIMITE_PAR_DEFAUT : Integer.parseInt(limite);
            OptionalLong curseur = avant == null ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(avant));
            return new RechercheJournal(Optional.ofNullable(operation).map(CodeOperation::new),
                    new RechercheJournal.Periode(jour(du), jour(au)), curseur, nombre);
        }

        private static Optional<LocalDate> jour(String texte) {
            try {
                return Optional.ofNullable(texte).map(LocalDate::parse);
            } catch (DateTimeParseException illisible) {
                throw new IllegalArgumentException("Date : AAAA-MM-JJ attendu.", illisible);
            }
        }
    }

    /** Page d'entrées, des plus récentes aux plus anciennes ; {@code suivant} : valeur de {@code avant} pour la suite. */
    public record PageEntrees(List<EntreeExportee> entrees, Long suivant) {
    }

    @GetMapping("/entrees")
    public PageEntrees entrees(Filtres filtres) {
        RechercheJournal.Page page = consulter.rechercher(filtres.recherche());
        return new PageEntrees(page.entrees().stream().map(EntreeExportee::de).toList(),
                page.suivant().isPresent() ? page.suivant().getAsLong() : null);
    }

    @GetMapping("/verification")
    public Integrite verifier() {
        return Integrite.de(consulter.verifierTout());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> parametresInvalides(IllegalArgumentException e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, e.getMessage());
    }

    /** Paramètre mal typé : le détail du convertisseur n'est pas recopié. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, String>> malType(MethodArgumentTypeMismatchException e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, "Paramètre « " + e.getName() + " » mal formé.");
    }
}
