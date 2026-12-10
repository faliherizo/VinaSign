package ca.vinaitsolution.vinasign.chiffrement.infrastructure.web;

import ca.vinaitsolution.vinasign.chiffrement.application.ConfigurerCleOrganisation;
import ca.vinaitsolution.vinasign.chiffrement.application.ConfigurerCleOrganisation.VueCle;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Clé de l'organisation (VS-133) : l'administrateur de l'organisation désigne le coffre et la clé qui enveloppe ses clés
 * de données. La clé de données elle-même n'est jamais exposée.
 */
@RestController
@RequestMapping("/api/v1/organisation/data-key")
@PreAuthorize("hasRole('administrateur-organisation')")
public class CleDonneesController {

    /** @param coffre code du référentiel {@code coffre-cles} */
    public record Demande(@NotBlank @Size(max = 40) String coffre, @NotBlank @Size(max = 400) String uriCle) {
    }

    private final ConfigurerCleOrganisation cle;

    public CleDonneesController(ConfigurerCleOrganisation cle) {
        this.cle = cle;
    }

    @PutMapping
    @Transactional
    public VueCle configurer(@Valid @RequestBody Demande d) {
        return cle.configurer(d.coffre(), d.uriCle());
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<VueCle> consulter() {
        return cle.consulter().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }
}
