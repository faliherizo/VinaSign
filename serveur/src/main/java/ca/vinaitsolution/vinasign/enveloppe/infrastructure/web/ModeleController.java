package ca.vinaitsolution.vinasign.enveloppe.infrastructure.web;

import ca.vinaitsolution.vinasign.commun.infrastructure.web.Idempotence;
import ca.vinaitsolution.vinasign.enveloppe.application.ConsulterModeles;
import ca.vinaitsolution.vinasign.enveloppe.application.CreerEnveloppeDepuisModele;
import ca.vinaitsolution.vinasign.enveloppe.application.EnregistrerModele;
import ca.vinaitsolution.vinasign.enveloppe.application.dto.VueEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ChampModele;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.RoleModele;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Modèles d'enveloppe de l'organisation (VS-062) : rôles et champs réutilisables, versionnés. Une révision ajoute une
 * version ; une enveloppe se crée d'une version, la dernière par défaut.
 */
@RestController
@RequestMapping("/api/v1/templates")
public class ModeleController {

    /** Rôle : code unique dans le modèle, ordre de signature, type (référentiel type-signataire), niveau exigé facultatif. */
    public record Role(@NotBlank @Size(max = 60) String code, @Min(1) @Max(100) int ordre, @NotBlank @Size(max = 60) String type,
                       @Size(max = 30) String niveau) {
    }

    /** Champ : rôle qui le remplit, type (référentiel type-champ), page, rectangle normalisé (0 à 1). */
    public record Champ(@NotBlank @Size(max = 60) String role, @NotBlank @Size(max = 30) String type, @NotBlank @Size(max = 120) String libelle,
                        @Min(1) int page, double x, double y, double largeur, double hauteur, boolean obligatoire) {
    }

    /** Modèle : nom, mode (référentiel mode-enveloppe), rôles et champs. */
    public record NouveauModele(@NotBlank @Size(max = 200) String nom, @NotBlank @Size(max = 30) String mode,
                                @NotNull @Size(min = 1, max = 50) List<@Valid Role> roles, @Size(max = 500) List<@Valid Champ> champs) {
    }

    /** Personne qui tient un rôle : mêmes données qu'un signataire, sans type ni ordre, que fixe le rôle. */
    public record Personne(@NotBlank @Size(max = 60) String role, @NotBlank @Size(max = 200) String nom, @Size(max = 320) String courriel,
                           @NotBlank @Size(max = 30) String langue, @Size(max = 300) String sujetExterne, @Size(max = 25) String telephone) {
    }

    /** Enveloppe à créer d'un modèle ; {@code version} absente : la dernière. */
    public record EnveloppeDuModele(@NotBlank @Size(max = 200) String externalReference, @NotNull Instant expiresAt, @Size(max = 60) String jurisdiction,
                                    @Min(1) Integer version, @NotNull @Size(min = 1, max = 50) List<@Valid Personne> signataires) {
    }

    /** Modèle rendu : une version. */
    public record VueModele(UUID id, int version, String nom, String mode, List<RoleModele> roles, List<ChampModele> champs, Instant creeLe) {

        static VueModele de(ModeleEnveloppe m) {
            return new VueModele(m.id(), m.version(), m.nom(), m.mode(), m.roles(), m.champs(), m.creeLe());
        }
    }

    private final EnregistrerModele enregistrement;
    private final ConsulterModeles consultation;
    private final CreerEnveloppeDepuisModele creation;
    private final Idempotence idempotence;

    public ModeleController(EnregistrerModele enregistrement, ConsulterModeles consultation, CreerEnveloppeDepuisModele creation,
                            Idempotence idempotence) {
        this.enregistrement = enregistrement;
        this.consultation = consultation;
        this.creation = creation;
        this.idempotence = idempotence;
    }

    @PostMapping
    @Transactional
    @PreAuthorize("hasAuthority('SCOPE_modeles-gerer') or hasRole('preparateur')")
    public ResponseEntity<VueModele> creer(@Valid @RequestBody NouveauModele corps) {
        VueModele m = VueModele.de(enregistrement.creer(demande(corps)));
        return ResponseEntity.created(URI.create("/api/v1/templates/" + m.id())).body(m);
    }

    @PutMapping("/{id}")
    @Transactional
    @PreAuthorize("hasAuthority('SCOPE_modeles-gerer') or hasRole('preparateur')")
    public VueModele reviser(@PathVariable UUID id, @Valid @RequestBody NouveauModele corps) {
        return VueModele.de(enregistrement.reviser(id, demande(corps)));
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('SCOPE_modeles-gerer', 'SCOPE_enveloppes-creer') or hasAnyRole('preparateur', 'auditeur')")
    public List<VueModele> lister() {
        return consultation.lister().stream().map(VueModele::de).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('SCOPE_modeles-gerer', 'SCOPE_enveloppes-creer') or hasAnyRole('preparateur', 'auditeur')")
    public VueModele consulter(@PathVariable UUID id, @RequestParam(required = false) @Min(1) Integer version) {
        return VueModele.de(consultation.consulter(id, version));
    }

    @PostMapping("/{id}/envelopes")
    @Transactional
    @PreAuthorize("(hasAuthority('SCOPE_enveloppes-creer') and hasAuthority('SCOPE_signataires-gerer')) or hasRole('preparateur')")
    public ResponseEntity<?> creerEnveloppe(@PathVariable UUID id, @RequestHeader(value = Idempotence.ENTETE, required = false) String cle,
                                            @Valid @RequestBody EnveloppeDuModele corps) {
        return idempotence.executer(cle, corps, () -> {
            VueEnveloppe e = creation.executer(new CreerEnveloppeDepuisModele.Demande(id, corps.version(), corps.externalReference(), corps.expiresAt(),
                    corps.jurisdiction(), corps.signataires().stream()
                    .map(p -> new CreerEnveloppeDepuisModele.Personne(p.role(), p.nom(), p.courriel(), p.langue(), p.sujetExterne(), p.telephone()))
                    .toList()));
            return ResponseEntity.created(URI.create("/api/v1/envelopes/" + e.id())).body(e);
        });
    }

    private static EnregistrerModele.Demande demande(NouveauModele m) {
        return new EnregistrerModele.Demande(m.nom(), m.mode(),
                m.roles().stream().map(r -> new RoleModele(r.code(), r.ordre(), r.type(), r.niveau())).toList(),
                m.champs() == null ? List.of() : m.champs().stream()
                        .map(c -> new ChampModele(c.role(), c.type(), c.libelle(), c.page(), c.x(), c.y(), c.largeur(), c.hauteur(), c.obligatoire()))
                        .toList());
    }
}
