package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.ControlerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.OperationIntrouvable;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InscriptionRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.RevocationRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ReponseErreur;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Double contrôle des opérations sensibles (VS-156), sur le connecteur interne seulement (mTLS) : la plateforme transmet
 * les propositions et décisions de personnes qu'elle a authentifiées par un second facteur, désignées par un identifiant
 * opaque. Le rôle de chacune est vérifié ici, d'après les habilitations du service.
 */
@RestController
@RequestMapping("/interne/v1/controle/operations")
public class OperationControleur {

    private final ControlerOperation controle;

    public OperationControleur(ControlerOperation controle) {
        this.controle = controle;
    }

    public record Proposition(String nature, Map<String, String> parametres, String proposeur) {
    }

    public record Decision(String decideur) {
    }

    public record Vue(UUID id, String nature, String objet, Map<String, String> parametres, String etat, String proposeur,
                      Instant proposeeLe, Instant expireLe, String decideur, Instant decideeLe) {
        static Vue de(OperationSensible o) {
            var d = o.decision();
            return new Vue(o.id(), o.nature().code(), o.objet(), o.parametres(), o.etat().code(), o.proposition().par().identifiant(),
                    o.proposition().le(), o.expireLe(), d.map(x -> x.par().identifiant()).orElse(null), d.map(x -> x.le()).orElse(null));
        }
    }

    @PostMapping
    public ResponseEntity<Vue> proposer(@RequestBody Proposition p) {
        OperationSensible o = controle.proposer(new ControlerOperation.Proposition(p.nature(), p.parametres() == null ? Map.of() : p.parametres(),
                new Decideur(p.proposeur())));
        return ResponseEntity.status(HttpStatus.CREATED).body(Vue.de(o));
    }

    /**
     * Opérations filtrées, plus récentes d'abord (au plus 200) ; avec {@code etat=proposee}, les propositions dont le délai
     * est échu sont exclues.
     */
    @GetMapping
    public List<Vue> lister(@RequestParam(required = false) String etat, @RequestParam(required = false) String nature) {
        return controle.lister(Optional.ofNullable(etat), Optional.ofNullable(nature)).stream().map(Vue::de).toList();
    }

    @GetMapping("/{id}")
    public Vue consulter(@PathVariable UUID id) {
        return Vue.de(controle.consulter(id));
    }

    @PostMapping("/{id}/approbation")
    public Vue approuver(@PathVariable UUID id, @RequestBody Decision d) {
        return Vue.de(controle.approuver(id, new Decideur(d.decideur())));
    }

    @PostMapping("/{id}/rejet")
    public Vue rejeter(@PathVariable UUID id, @RequestBody Decision d) {
        return Vue.de(controle.rejeter(id, new Decideur(d.decideur())));
    }

    @ExceptionHandler({IllegalArgumentException.class, NullPointerException.class})
    ResponseEntity<Map<String, String>> invalide(RuntimeException e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, "Demande invalide : " + e.getMessage());
    }

    /** Corps illisible ou paramètre mal typé : le détail du convertisseur n'est pas recopié. */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    ResponseEntity<Map<String, String>> malForme(Exception e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, "Demande invalide : paramètre ou corps mal formé.");
    }

    @ExceptionHandler(OperationIntrouvable.class)
    ResponseEntity<Map<String, String>> introuvable(OperationIntrouvable e) {
        return ReponseErreur.de(HttpStatus.NOT_FOUND, ReponseErreur.INTROUVABLE, e.getMessage());
    }

    @ExceptionHandler(ControleRefuse.HabilitationInsuffisante.class)
    ResponseEntity<Map<String, String>> nonHabilite(ControleRefuse e) {
        return ReponseErreur.de(HttpStatus.FORBIDDEN, ReponseErreur.HABILITATION_INSUFFISANTE, e.getMessage());
    }

    @ExceptionHandler(ControleRefuse.MemePersonne.class)
    ResponseEntity<Map<String, String>> memePersonne(ControleRefuse e) {
        return ReponseErreur.de(HttpStatus.FORBIDDEN, ReponseErreur.MEME_PERSONNE, e.getMessage());
    }

    @ExceptionHandler({ControleRefuse.DejaDecidee.class, InscriptionRevocations.StatutModifieEntreTemps.class})
    ResponseEntity<Map<String, String>> dejaDecidee(RuntimeException e) {
        return ReponseErreur.de(HttpStatus.CONFLICT, ReponseErreur.DEJA_DECIDEE, e.getMessage());
    }

    /**
     * Autre état incompatible (journal non consigné, module indisponible…) : son message peut nommer un élément interne,
     * il n'est donc pas recopié.
     */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<Map<String, String>> conflit(IllegalStateException e) {
        return ReponseErreur.de(HttpStatus.CONFLICT, ReponseErreur.CONFLIT, "Opération impossible dans l'état actuel du service ; réessayer.");
    }

    @ExceptionHandler(RevocationRefusee.class)
    ResponseEntity<Map<String, String>> revocationRefusee(RevocationRefusee e) {
        return ReponseErreur.de(HttpStatus.UNPROCESSABLE_ENTITY, ReponseErreur.REVOCATION_REFUSEE, e.getMessage());
    }

    @ExceptionHandler(ControleRefuse.class)
    ResponseEntity<Map<String, String>> refuse(ControleRefuse e) {
        return ReponseErreur.de(HttpStatus.UNPROCESSABLE_ENTITY, ReponseErreur.CONTROLE_REFUSE, e.getMessage());
    }
}
