package ca.vinaitsolution.vinasign.confiance.infrastructure.web;

import ca.vinaitsolution.vinasign.confiance.application.ChoisirFournisseurConfiance;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fournisseur de confiance de l'organisation, par juridiction (VS-157) : réservé à son administrateur. Les fournisseurs
 * et les juridictions sont ceux des référentiels {@code fournisseur-confiance} et {@code juridiction}.
 */
@RestController
@RequestMapping("/api/v1/trust-providers")
@PreAuthorize("hasRole('administrateur-organisation')")
public class FournisseurConfianceController {

    /** Code du fournisseur choisi. */
    public record Choix(@NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,59}") String fournisseur) {
    }

    private final ChoisirFournisseurConfiance choisir;

    public FournisseurConfianceController(ChoisirFournisseurConfiance choisir) {
        this.choisir = choisir;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<ChoisirFournisseurConfiance.Vue> consulter() {
        return choisir.consulter();
    }

    /** Une juridiction hors du format d'un code de référentiel est refusée (400) par le cas d'utilisation. */
    @PutMapping("/{juridiction}")
    @Transactional
    public ChoisirFournisseurConfiance.Vue choisir(@PathVariable String juridiction,
                                                   @Valid @RequestBody Choix corps) {
        return choisir.choisir(juridiction, corps.fournisseur());
    }
}
