package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.ConsulterDemandes;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.DeciderDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.DemandeIntrouvable;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.DeposerDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.Dossier;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.MotifsDeRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ApprobateurNonDistinct;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeDejaDecidee;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.EnregistrementRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Autorité d'enregistrement (VS-172), sur le connecteur interne seulement (mTLS) : la plateforme dépose les demandes de
 * ses organisations vérifiées et transmet les décisions de ses opérateurs, qu'elle a authentifiés. L'opérateur est
 * désigné par un identifiant opaque, jamais par son nom.
 */
@RestController
@RequestMapping("/interne/v1/enregistrement")
public class DemandeControleur {

    private final DeposerDemande deposer;
    private final DeciderDemande decider;
    private final ConsulterDemandes consulter;

    public DemandeControleur(DeposerDemande deposer, DeciderDemande decider, ConsulterDemandes consulter) {
        this.deposer = deposer;
        this.decider = decider;
        this.consulter = consulter;
    }

    /** @param demandePkcs10 demande PKCS#10 en DER, codée en base64 */
    public record Depot(String autorite, String profil, String sujet, String demandePkcs10, String demandeur) {
    }

    public record Approbation(String approbateur) {
    }

    public record Refus(String approbateur, String motif) {
    }

    public record Delivrance(String numero, String certificat) {
        static Delivrance de(CertificatEmis c) {
            return new Delivrance(c.numero(), Base64.getEncoder().encodeToString(c.der()));
        }
    }

    public record Vue(UUID id, String autorite, String profil, String sujet, String etat, String demandeur, Instant deposeeLe,
                      String approbateur, Instant decideeLe, String motif, Delivrance certificat) {
        static Vue de(DemandeCertificat d, Optional<CertificatEmis> certificat) {
            var decision = d.decision();
            return new Vue(d.id(), d.objet().autorite(), d.objet().profil(), d.objet().sujet(), d.etat().code(),
                    d.depot().demandeur().identifiant(), d.depot().le(),
                    decision.map(x -> x.approbateur().identifiant()).orElse(null), decision.map(x -> x.le()).orElse(null),
                    decision.flatMap(x -> x.motif()).map(MotifRefus::code).orElse(null), certificat.map(Delivrance::de).orElse(null));
        }
    }

    @PostMapping("/demandes")
    public ResponseEntity<Vue> deposer(@RequestBody Depot depot) {
        DemandeCertificat demande = deposer.deposer(new DeposerDemande.Requete(depot.autorite(), depot.profil(), depot.sujet(),
                Base64.getDecoder().decode(depot.demandePkcs10()), new Operateur(depot.demandeur())));
        return ResponseEntity.status(HttpStatus.CREATED).body(Vue.de(demande, Optional.empty()));
    }

    @GetMapping("/demandes/{id}")
    public Vue consulter(@PathVariable UUID id) {
        Dossier dossier = consulter.dossier(id);
        return Vue.de(dossier.demande(), dossier.certificat());
    }

    @PostMapping("/demandes/{id}/approbation")
    public Delivrance approuver(@PathVariable UUID id, @RequestBody Approbation approbation) {
        return Delivrance.de(decider.approuver(id, new Operateur(approbation.approbateur())));
    }

    @PostMapping("/demandes/{id}/refus")
    public Vue refuser(@PathVariable UUID id, @RequestBody Refus refus) {
        return Vue.de(decider.refuser(id, new Operateur(refus.approbateur()), new MotifRefus(refus.motif())), Optional.empty());
    }

    @GetMapping("/motifs-refus")
    public List<MotifsDeRefus.Libelle> motifs() {
        return consulter.motifs();
    }

    @ExceptionHandler({IllegalArgumentException.class, NullPointerException.class})
    ResponseEntity<Map<String, String>> invalide(RuntimeException e) {
        return erreur(HttpStatus.BAD_REQUEST, "Demande invalide : " + e.getMessage());
    }

    @ExceptionHandler(DemandeIntrouvable.class)
    ResponseEntity<Map<String, String>> introuvable(DemandeIntrouvable e) {
        return erreur(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ApprobateurNonDistinct.class)
    ResponseEntity<Map<String, String>> nonDistinct(ApprobateurNonDistinct e) {
        return erreur(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(DemandeDejaDecidee.class)
    ResponseEntity<Map<String, String>> dejaDecidee(DemandeDejaDecidee e) {
        return erreur(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(EnregistrementRefuse.class)
    ResponseEntity<Map<String, String>> refuse(EnregistrementRefuse e) {
        return erreur(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> erreur(HttpStatus statut, String message) {
        return ResponseEntity.status(statut).body(Map.of("erreur", message));
    }
}
