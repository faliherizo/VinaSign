package ca.vinaitsolution.vinasign.confiance.infrastructure.web;

import ca.vinaitsolution.vinasign.confiance.application.ConsulterListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.application.ModifierListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.AncreDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.EmpreinteAncre;
import ca.vinaitsolution.vinasign.confiance.domain.ListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Liste de confiance VinaSign (VS-190), tenue par l'administrateur de la plateforme : chaque ajout ou retrait produit
 * une version, consignée avec son acteur et son motif (référentiel {@code motif-liste-confiance}).
 */
@RestController
@RequestMapping("/api/v1/platform/trust-list")
@PreAuthorize("hasRole('administrateur-plateforme')")
public class ListeDeConfianceController {

    /** Certificat d'AC en PEM, et motif de l'ajout. */
    public record Ajout(@NotBlank @Size(max = 20_000) String certificat, @NotBlank @Size(max = 60) String motif) {
    }

    /** Motif du retrait. */
    public record Retrait(@NotBlank @Size(max = 60) String motif) {
    }

    /** Ancre de la liste : empreinte SHA-256 du certificat, sujet, fin de validité. */
    public record VueAncre(String empreinte, String sujet, Instant fin) {

        static VueAncre de(AncreDeConfiance a) {
            return new VueAncre(a.empreinte().hex(), a.sujet(), a.fin());
        }
    }

    /** Une version de la liste : opération et motif (codes de référentiel), acteur, instant. */
    public record VueModification(long version, String operation, String empreinte, String motif, String acteur, Instant le) {

        static VueModification de(ModificationListe m) {
            return new VueModification(m.version(), m.operation().code(), m.ancre().empreinte().hex(), m.motif(),
                    m.acteur().reference(), m.le());
        }
    }

    /** Liste courante et son historique complet. */
    public record VueListe(long version, List<VueAncre> ancres, List<VueModification> historique) {
    }

    private final ConsulterListeDeConfiance consulter;
    private final ModifierListeDeConfiance modifier;

    public ListeDeConfianceController(ConsulterListeDeConfiance consulter, ModifierListeDeConfiance modifier) {
        this.consulter = consulter;
        this.modifier = modifier;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public VueListe consulter() {
        List<ModificationListe> historique = consulter.historique();
        ListeDeConfiance liste = ListeDeConfiance.rejouer(historique);
        return new VueListe(liste.version(), liste.ancres().stream().map(VueAncre::de).toList(),
                historique.stream().map(VueModification::de).toList());
    }

    @PostMapping("/anchors")
    @Transactional
    public ResponseEntity<VueModification> ajouter(@Valid @RequestBody Ajout corps) {
        ModificationListe m = modifier.ajouter(corps.certificat().getBytes(StandardCharsets.US_ASCII), corps.motif());
        return ResponseEntity.created(URI.create("/api/v1/platform/trust-list")).body(VueModification.de(m));
    }

    @PostMapping("/anchors/{empreinte}/removal")
    @Transactional
    public VueModification retirer(@PathVariable String empreinte, @Valid @RequestBody Retrait corps) {
        return VueModification.de(modifier.retirer(new EmpreinteAncre(empreinte), corps.motif()));
    }
}
