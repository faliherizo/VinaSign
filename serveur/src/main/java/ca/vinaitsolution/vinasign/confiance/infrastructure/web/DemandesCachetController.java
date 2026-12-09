package ca.vinaitsolution.vinasign.confiance.infrastructure.web;

import ca.vinaitsolution.vinasign.confiance.application.DeciderCachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.DecisionsEnregistrement.MotifRefus;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Demandes de cachet d'organisation en attente d'une décision (VS-171, VS-172), pour l'opérateur d'enregistrement :
 * rôle de la plateforme accordé seulement après une authentification multifacteur (référentiel {@code role-portail}).
 * L'autorité d'enregistrement refuse que l'opérateur soit aussi le demandeur. Sans les services de confiance, la route
 * répond « introuvable » plutôt que de disparaître : l'inventaire de l'API reste le même partout.
 */
@RestController
@RequestMapping("/api/v1/platform/seal-requests")
@PreAuthorize("hasRole('operateur-enregistrement')")
public class DemandesCachetController {

    /** Cachet déposé : sujet du certificat demandé, demandeur (référence opaque), date de la demande. */
    public record VueDemande(UUID id, String sujet, String demandeur, Instant demandeLe) {

        static VueDemande de(CachetOrganisation c) {
            return new VueDemande(c.id(), c.origine().sujet(), c.origine().demandeur(), c.origine().le());
        }
    }

    /** Motif de refus de l'autorité : code et libellés par langue, l'interface choisit la sienne. */
    public record VueMotif(String code, Map<String, String> libelles) {
    }

    public record Refus(@NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,63}") String motif) {
    }

    private final ObjectProvider<DeciderCachetOrganisation> decider;

    public DemandesCachetController(ObjectProvider<DeciderCachetOrganisation> decider) {
        this.decider = decider;
    }

    private DeciderCachetOrganisation decider() {
        DeciderCachetOrganisation d = decider.getIfAvailable();
        if (d == null) {
            throw DecisionCachetRefusee.cachetsInactifs();
        }
        return d;
    }

    @GetMapping
    public List<VueDemande> enAttente() {
        return decider().enAttente().stream().map(VueDemande::de).sorted(Comparator.comparing(VueDemande::demandeLe)).toList();
    }

    @GetMapping("/refusal-reasons")
    public List<VueMotif> motifs() {
        return decider().motifs().stream().sorted(Comparator.comparingInt(MotifRefus::ordre)).map(m -> new VueMotif(m.code(), m.libelles())).toList();
    }

    @PostMapping("/{id}/approval")
    public ResponseEntity<Void> approuver(@PathVariable UUID id) {
        decider().approuver(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/refusal")
    public ResponseEntity<Void> refuser(@PathVariable UUID id, @Valid @RequestBody Refus refus) {
        decider().refuser(id, refus.motif());
        return ResponseEntity.noContent().build();
    }
}
