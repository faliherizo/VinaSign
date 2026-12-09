package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.ControlerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.OperationIntrouvable;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.RevocationRefusee;
import java.time.Instant;
import java.util.Map;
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
        return erreur(HttpStatus.BAD_REQUEST, "Demande invalide : " + e.getMessage());
    }

    @ExceptionHandler(OperationIntrouvable.class)
    ResponseEntity<Map<String, String>> introuvable(OperationIntrouvable e) {
        return erreur(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({ControleRefuse.HabilitationInsuffisante.class, ControleRefuse.MemePersonne.class})
    ResponseEntity<Map<String, String>> interdit(ControleRefuse e) {
        return erreur(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler({ControleRefuse.DejaDecidee.class, IllegalStateException.class})
    ResponseEntity<Map<String, String>> conflit(RuntimeException e) {
        return erreur(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler({ControleRefuse.class, RevocationRefusee.class})
    ResponseEntity<Map<String, String>> refuse(RuntimeException e) {
        return erreur(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> erreur(HttpStatus statut, String message) {
        return ResponseEntity.status(statut).body(Map.of("erreur", message));
    }
}
