package ca.vinaitsolution.vinasign.servicesconfiance.controle.application;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.ExecuteurOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.Habilitations;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.IdentifiantsOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.JournalControle;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.NaturesOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.OperationsSensibles;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.EtatOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.NatureOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Double contrôle des opérations sensibles (VS-156) : proposition, approbation par une seconde personne distincte du
 * même rôle, rejet. L'approbation est d'abord enregistrée (une seule de deux approbations concurrentes passe), puis
 * exécutée ; si l'exécution échoue, l'opération revient à l'état proposé et l'échec est rendu. Une nature à une seule
 * personne est exécutée dès sa proposition. Chaque étape est consignée au journal des opérations.
 */
public class ControlerOperation {

    /** Plafond d'une liste : la console affiche les plus récentes, jamais tout l'historique d'un coup. */
    static final int LISTE_MAXIMALE = 200;

    /** Référentiels et habilitations. */
    public record Regles(NaturesOperation natures, Habilitations habilitations) {
    }

    /** Journal, identifiants, horloge. */
    public record Traces(JournalControle journal, IdentifiantsOperation identifiants, Clock horloge) {
    }

    /** Ce qui est proposé. */
    public record Proposition(String nature, Map<String, String> parametres, Decideur proposeur) {
    }

    private final OperationsSensibles operations;
    private final Regles regles;
    private final Map<String, ExecuteurOperation> executeurs;
    private final Traces traces;

    public ControlerOperation(OperationsSensibles operations, Regles regles, List<ExecuteurOperation> executeurs, Traces traces) {
        this.operations = operations;
        this.regles = regles;
        this.executeurs = executeurs.stream().collect(Collectors.toUnmodifiableMap(ExecuteurOperation::nature, Function.identity()));
        this.traces = traces;
    }

    public OperationSensible proposer(Proposition p) {
        NatureOperation nature = regles.natures().active(p.nature()).orElseThrow(() -> new NatureInconnue(p.nature()));
        ExecuteurOperation executeur = executeur(nature.code());
        OperationSensible proposee = OperationSensible.proposer(traces.identifiants().suivant(), nature, executeur.objet(p.parametres()), p.parametres(),
                new OperationSensible.Proposition(p.proposeur(), traces.horloge().instant()), regles.habilitations().roles(p.proposeur()));
        executeur.verifier(proposee);
        operations.enregistrer(proposee);
        traces.journal().proposee(proposee);
        return nature.exigeDoubleControle() ? proposee : approuver(proposee, p.proposeur());
    }

    public OperationSensible approuver(UUID id, Decideur approbateur) {
        return approuver(trouver(id), approbateur);
    }

    public OperationSensible rejeter(UUID id, Decideur decideur) {
        OperationSensible operation = trouver(id).rejeter(decision(decideur), regles.habilitations().roles(decideur));
        operations.decider(operation);
        traces.journal().decidee(operation);
        return operation;
    }

    public OperationSensible consulter(UUID id) {
        return trouver(id);
    }

    /**
     * Opérations filtrées par état et nature, plus récentes d'abord, au plus {@value #LISTE_MAXIMALE}. Les opérations
     * proposées dont le délai est échu ne sont pas rendues comme proposées : plus personne ne peut les décider.
     *
     * @param etat code d'état ({@code proposee}, {@code approuvee}, {@code rejetee})
     * @throws IllegalArgumentException si l'état n'existe pas
     */
    public List<OperationSensible> lister(Optional<String> etat, Optional<String> nature) {
        Optional<EtatOperation> filtre = etat.map(EtatOperation::depuisCode);
        Instant maintenant = traces.horloge().instant();
        // Seule une opération proposée peut être expirée : dès qu'un état est demandé, écarter les expirées ne retire
        // que des propositions échues ; sans filtre, la liste complète les garde.
        return operations.lister(filtre, nature, LISTE_MAXIMALE).stream()
                .filter(o -> filtre.isEmpty() || !o.estExpiree(maintenant))
                .toList();
    }

    private OperationSensible approuver(OperationSensible proposee, Decideur approbateur) {
        OperationSensible approuvee = proposee.approuver(decision(approbateur), regles.habilitations().roles(approbateur));
        operations.decider(approuvee);
        try {
            executeur(approuvee.nature().code()).executer(approuvee);
        } catch (RuntimeException echec) {
            operations.annuler(approuvee);
            throw echec;
        }
        traces.journal().decidee(approuvee);
        return approuvee;
    }

    private OperationSensible.Decision decision(Decideur par) {
        return new OperationSensible.Decision(par, traces.horloge().instant());
    }

    private ExecuteurOperation executeur(String nature) {
        ExecuteurOperation e = executeurs.get(nature);
        if (e == null) {
            throw new NatureInconnue(nature);
        }
        return e;
    }

    private OperationSensible trouver(UUID id) {
        return operations.trouver(id).orElseThrow(OperationIntrouvable::new);
    }
}
