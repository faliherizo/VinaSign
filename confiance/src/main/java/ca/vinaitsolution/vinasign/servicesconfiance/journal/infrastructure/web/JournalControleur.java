package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ReponseErreur;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.AncrerJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ExporterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.VerifierExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal.HorodatageIndisponible;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ExportRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.SceauExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerdictExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.JournalProprietes;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web.LectureExport.ExportIllisible;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Journal des opérations de confiance, sur le connecteur interne seulement (mTLS). L'export, signé (format 2), porte de
 * quoi le vérifier sans VinaSign : algorithme et forme canonique des entrées, jetons d'ancrage des rangs couverts,
 * certificats de la TSA, et le sceau, jeton VinaSign Time sur la forme canonique de l'export.
 */
@RestController
@RequestMapping("/interne/v1/journal")
public class JournalControleur {

    static final String FORMAT_1 = "vinasign-journal-confiance/1";
    static final String FORME_CANONIQUE = "rang|microsecondes depuis l'époque Unix|operation|acteur|objet|details|precedente";
    static final String ANCRAGE = "jeton RFC 3161 de VinaSign Time ; messageImprint : SHA-256, les 32 octets de la tête au rang";
    static final String EXPORT_ILLISIBLE = "export-illisible";
    static final String EXPORT_TROP_VOLUMINEUX = "export-trop-volumineux";
    static final String HORODATAGE_INDISPONIBLE = "horodatage-indisponible";

    /** Cas d'usage du journal, assemblés une fois. */
    public record Usages(ConsulterJournal consulter, ExporterJournal exporter, VerifierExport verifier, AncrerJournal ancrer) {
    }

    private final Usages usages;
    private final LectureExport lecture;
    private final int tailleMaximale;

    /** Un export déposé compte au plus une page d'entrées, et autant d'ancrages. */
    public JournalControleur(Usages usages, JournalProprietes proprietes) {
        this.usages = usages;
        this.lecture = new LectureExport(proprietes.taillePage());
        this.tailleMaximale = proprietes.tailleMaximaleExport();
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

    public record AncrageExporte(long rang, String tete, String instant, String jeton) {
        static AncrageExporte de(Ancrage a) {
            return new AncrageExporte(a.rang(), a.tete().hex(), a.jeton().instant().toString(),
                    Base64.getEncoder().encodeToString(a.jeton().der()));
        }
    }

    public record SceauExporte(String formeCanonique, String empreinte, String instant, String jeton) {
        static SceauExporte de(ExporterJournal.Sceau s) {
            return new SceauExporte(SceauExport.FORME, s.empreinte().hex(), s.jeton().instant().toString(),
                    Base64.getEncoder().encodeToString(s.jeton().der()));
        }
    }

    public record Export(String format, String algorithme, String formeCanonique, String origine, List<EntreeExportee> entrees,
                         Verification verification, String ancrage, List<AncrageExporte> ancrages, List<String> certificatsTsa,
                         SceauExporte sceau) {
        static Export de(ExporterJournal.ExportSigne e) {
            return new Export(ExporterJournal.FORMAT, "SHA-256", FORME_CANONIQUE, Empreinte.ORIGINE.hex(),
                    e.entrees().stream().map(EntreeExportee::de).toList(), Verification.de(e.verification()), ANCRAGE,
                    e.ancrages().stream().map(AncrageExporte::de).toList(),
                    e.certificats().stream().map(Base64.getEncoder()::encodeToString).toList(), SceauExporte.de(e.sceau()));
        }
    }

    @GetMapping
    public Export exporter(@RequestParam(defaultValue = "1") long depuis, @RequestParam(defaultValue = "100") int limite) {
        return Export.de(usages.exporter().exporter(depuis, limite));
    }

    /** Vérification complète et instant du dernier jeton d'ancrage, nul tant qu'aucun ancrage n'est fait. */
    public record Integrite(boolean integre, long entrees, Long rupture, String tete, Instant dernierAncrage) {
        static Integrite de(VerificationChaine v, Optional<Instant> dernierAncrage) {
            Verification verification = Verification.de(v);
            return new Integrite(verification.integre(), verification.entrees(), verification.rupture(), verification.tete(),
                    dernierAncrage.orElse(null));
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
        RechercheJournal.Page page = usages.consulter().rechercher(filtres.recherche());
        return new PageEntrees(page.entrees().stream().map(EntreeExportee::de).toList(),
                page.suivant().isPresent() ? page.suivant().getAsLong() : null);
    }

    @GetMapping("/verification")
    public Integrite verifier() {
        return Integrite.de(usages.consulter().verifierTout(), usages.ancrer().dernierAncrage());
    }

    /** Contrôle d'un jeton : instant attesté s'il est valide, motif sinon. */
    public record Controle(boolean valide, Instant instant, String motif) {
        static Controle de(ControleJeton c) {
            return switch (c) {
                case ControleJeton.Valide v -> new Controle(true, v.instant(), null);
                case ControleJeton.Invalide i -> new Controle(false, null, i.motif().code());
            };
        }
    }

    public record ControleAncrageRendu(long rang, boolean valide, Instant instant, String motif) {
    }

    /**
     * Verdict sur un export déposé : {@code integre}, {@code rupture} (rang fautif), {@code jeton-invalide} (rang du premier
     * jeton invalide) ou {@code sceau-invalide} ; détail de chaque jeton. Rien du contenu reçu n'est recopié, hors rangs.
     */
    public record VerdictRendu(String format, String verdict, long entrees, Long premierRang, Long dernierRang, Long rupture,
                               Long rangJetonInvalide, boolean scelle, Controle sceau, List<ControleAncrageRendu> ancrages) {
        static VerdictRendu de(ExportRecu export, VerdictExport v) {
            List<Entree> lues = export.entrees();
            OptionalLong invalide = v.rangJetonInvalide();
            return new VerdictRendu(v.format(), v.etat().code(), lues.size(), lues.isEmpty() ? null : lues.get(0).rang(),
                    lues.isEmpty() ? null : lues.get(lues.size() - 1).rang(),
                    v.chaine().rupture().isPresent() ? v.chaine().rupture().getAsLong() : null,
                    invalide.isPresent() ? invalide.getAsLong() : null, v.sceau().isPresent(), v.sceau().map(Controle::de).orElse(null),
                    v.ancrages().stream().map(a -> {
                        Controle c = Controle.de(a.controle());
                        return new ControleAncrageRendu(a.rang(), c.valide(), c.instant(), c.motif());
                    }).toList());
        }
    }

    /** Le corps est lu borné : au-delà de la taille configurée, refus sans le lire davantage. */
    @PostMapping(path = "/export/verification", consumes = "application/json")
    public ResponseEntity<?> verifierExport(HttpServletRequest requete) throws IOException {
        byte[] corps;
        try (InputStream flux = requete.getInputStream()) {
            corps = flux.readNBytes(tailleMaximale + 1);
        }
        if (corps.length > tailleMaximale) {
            return ReponseErreur.de(HttpStatus.PAYLOAD_TOO_LARGE, EXPORT_TROP_VOLUMINEUX,
                    "Export trop volumineux : " + tailleMaximale + " octets au plus.");
        }
        ExportRecu export = lecture.lire(corps);
        return ResponseEntity.ok(VerdictRendu.de(export, usages.verifier().verifier(export)));
    }

    @ExceptionHandler(ExportIllisible.class)
    ResponseEntity<Map<String, String>> exportIllisible(ExportIllisible e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, EXPORT_ILLISIBLE, e.getMessage());
    }

    @ExceptionHandler(HorodatageIndisponible.class)
    ResponseEntity<Map<String, String>> horodatageIndisponible(HorodatageIndisponible e) {
        return ReponseErreur.de(HttpStatus.SERVICE_UNAVAILABLE, HORODATAGE_INDISPONIBLE,
                "VinaSign Time n'a pas pu sceller l'export ; réessayez.");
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
