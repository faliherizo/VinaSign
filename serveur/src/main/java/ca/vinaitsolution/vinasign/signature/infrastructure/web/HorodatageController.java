package ca.vinaitsolution.vinasign.signature.infrastructure.web;

import ca.vinaitsolution.vinasign.commun.infrastructure.web.GestionErreurs;
import ca.vinaitsolution.vinasign.signature.application.HorodaterEmpreinte;
import ca.vinaitsolution.vinasign.signature.application.port.Horodatage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Base64;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Horodatage des documents des applications clientes par VinaSign Time (VS-165) ; le document ne transite jamais. */
@RestController
public class HorodatageController {

    /** Empreinte SHA-256 du document, en hexadécimal. */
    public record Demande(@NotBlank @Pattern(regexp = "[0-9a-fA-F]{64}") String sha256) {
    }

    /** Jeton RFC 3161 (DER encodé en base64), heure attestée et numéro de série (hexadécimal). */
    public record Jeton(String jeton, Instant horodatage, String numeroSerie) {
    }

    /** Horodatages remis dans le mois, quota du plan (absent : sans limite) et ventilation par application cliente. */
    public record Usage(String mois, long horodatages, Long quota, List<UsageApplication> applications) {
    }

    /** Jetons remis à une application dans le mois ; {@code nom} absent si elle n'est plus au registre. */
    public record UsageApplication(String client, String nom, long horodatages, Instant dernierAppel) {

        static UsageApplication de(HorodaterEmpreinte.UsageApplication a) {
            return new UsageApplication(a.client(), a.nom().orElse(null), a.horodatages(), a.dernierAppel());
        }
    }

    private final HorodaterEmpreinte horodatage;

    public HorodatageController(HorodaterEmpreinte horodatage) {
        this.horodatage = horodatage;
    }

    /**
     * Sans transaction englobante, à dessein : la réservation est validée avant l'appel à l'autorité, sinon le verrou
     * de la ligne du mois serait tenu pendant l'aller-retour réseau et sérialiserait tous les horodatages de
     * l'organisation. Chaque instruction porte l'organisation courante (source de données organisation, RLS).
     */
    @PostMapping("/api/v1/timestamps")
    @PreAuthorize("hasAuthority('SCOPE_horodatage')")
    public Jeton horodater(@Valid @RequestBody Demande corps) {
        Horodatage.Jeton j = horodatage.executer(corps.sha256());
        return new Jeton(Base64.getEncoder().encodeToString(j.der()), j.horodatage(), j.numeroSerie());
    }

    /** {@code mois} au format AAAA-MM ; absent : le mois courant de l'horloge de la plateforme. */
    @GetMapping("/api/v1/timestamps/usage")
    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('SCOPE_horodatage') or hasRole('administrateur-organisation')")
    public Usage usage(@RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{2}") String mois) {
        HorodaterEmpreinte.Usage u = horodatage.usage(mois == null ? null : YearMonth.parse(mois));
        return new Usage(u.mois().toString(), u.horodatages(), u.quota().isPresent() ? u.quota().getAsLong() : null,
                u.applications().stream().map(UsageApplication::de).toList());
    }

    /**
     * Aucune autorité n'a rendu de jeton : l'appelant peut réessayer. Le détail reste au journal ; la réponse ne nomme
     * aucune adresse interne. La réservation a déjà été libérée par le cas d'usage.
     */
    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail indisponible(IllegalStateException e) {
        return GestionErreurs.probleme(HttpStatus.SERVICE_UNAVAILABLE, "horodatage-indisponible",
                "Le service d'horodatage est momentanément indisponible ; réessayer plus tard.");
    }
}
