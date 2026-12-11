package ca.vinaitsolution.vinasign.signature.infrastructure.web;

import ca.vinaitsolution.vinasign.commun.domain.CodeLangue;
import ca.vinaitsolution.vinasign.commun.infrastructure.VinaSignProprietes;
import ca.vinaitsolution.vinasign.signature.application.ProduireRapportVerification;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rapport PDF de VinaSign Verify (VS-191) : le même PDF que pour {@code POST /api/v1/verifications}, la même vérification,
 * rendue en un rapport à conserver. Route distincte plutôt qu'une négociation {@code Accept: application/pdf} sur la
 * vérification : le corps de la requête est déjà un PDF, une réponse de même type sur la même route serait ambiguë pour
 * les clients générés, et la surface publique se motive route par route. Publique, sous le même limiteur de débit ;
 * le document n'est gardé que le temps de la requête, ni conservé ni journalisé.
 */
@RestController
public class RapportVerificationController {

    private final ProduireRapportVerification rapport;
    private final CodeLangue principale;

    public RapportVerificationController(ProduireRapportVerification rapport, VinaSignProprietes proprietes) {
        this.rapport = rapport;
        this.principale = new CodeLangue(proprietes.languePrincipale());
    }

    /** @param langue langue du rapport (ISO 639-1) ; à défaut, la langue préférée du navigateur, puis la langue principale */
    @Operation(summary = "Rapport PDF de la vérification d'un PDF signé (VS-191)", requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true, description = "Le PDF signé à vérifier, tel quel ; ni conservé ni journalisé.",
            content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE, schema = @Schema(type = "string", format = "binary"))))
    @PostMapping(value = "/api/v1/verifications/rapport", consumes = MediaType.APPLICATION_PDF_VALUE, produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> rapport(HttpServletRequest requete, @RequestParam(required = false) String langue) throws IOException {
        byte[] contenu;
        try (InputStream corps = requete.getInputStream()) {
            contenu = corps.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, rapport.tailleMax() + 1));
        }
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"rapport-verification.pdf\"")
                .body(rapport.executer(contenu, langue(langue, requete)));
    }

    /** Le paramètre explicite prime sur l'en-tête Accept-Language (déjà trié par poids par le conteneur), qui prime sur la langue principale. */
    private CodeLangue langue(String parametre, HttpServletRequest requete) {
        if (parametre != null && !parametre.isBlank()) {
            return new CodeLangue(parametre);
        }
        if (requete.getHeader(HttpHeaders.ACCEPT_LANGUAGE) == null) {
            return principale;
        }
        return Collections.list(requete.getLocales()).stream().map(Locale::getLanguage).filter(l -> l.length() == 2)
                .findFirst().map(CodeLangue::new).orElse(principale);
    }
}
