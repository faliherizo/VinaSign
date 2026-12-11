package ca.vinaitsolution.vinasign.confiance.infrastructure.web;

import ca.vinaitsolution.vinasign.confiance.application.DeciderCachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.DossierCachet;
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
 * Demandes de cachet d'organisation en attente d'une décision (VS-171, VS-172), pour l'opérateur d'enregistrement, depuis
 * la console d'exploitation (écran « Demandes ») ou le portail ({@code /cachets}) :
 * rôle de la plateforme accordé seulement après une authentification multifacteur (référentiel {@code role-portail}).
 * L'autorité d'enregistrement refuse que l'opérateur soit aussi le demandeur. Sans les services de confiance, la route
 * répond « introuvable » plutôt que de disparaître : l'inventaire de l'API reste le même partout.
 */
@RestController
@RequestMapping("/api/v1/platform/seal-requests")
@PreAuthorize("hasRole('operateur-enregistrement')")
public class DemandesCachetController {

    /**
     * Cachet déposé, avec ce qu'il faut pour décider (maquette 02) : nom distinctif demandé, AC et profil, date de la
     * vérification de l'organisation (le cachet est demandé à cette vérification, VS-122), clé générée dans le module,
     * demandeur (référence opaque et nom connu), et si la personne connectée peut décider — sinon la raison, stable.
     */
    public record VueDemande(UUID id, String sujet, String demandeur, Instant demandeLe, String autorite, String profil,
                             Instant organisationVerifieeLe, boolean cleDansLeModule, String demandeurNom, boolean demandeeParMoi,
                             boolean peutDecider, String raison) {

        static VueDemande de(DossierCachet d) {
            CachetOrganisation c = d.cachet();
            return new VueDemande(c.id(), c.origine().sujet(), c.origine().demandeur(), c.origine().le(), d.emission().autorite(),
                    d.emission().profil(), c.origine().le(), d.cleDansLeModule(), d.demandeurNom(), d.demandeeParMoi(), d.peutDecider(),
                    d.raison().orElse(null));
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
        return decider().dossiers().stream().map(VueDemande::de).sorted(Comparator.comparing(VueDemande::demandeLe)).toList();
    }

    /** Détail d'une demande en attente ; une demande déjà décidée ou inconnue est introuvable. */
    @GetMapping("/{id}")
    public VueDemande demande(@PathVariable UUID id) {
        return VueDemande.de(decider().dossier(id));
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
