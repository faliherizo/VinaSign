package ca.vinaitsolution.vinasign.servicesconfiance.controle.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Opération sensible sous contrôle (VS-156) : proposée par une personne qui en a le rôle, puis, si la nature exige le
 * double contrôle, approuvée par une seconde personne distincte qui a le même rôle, avant l'échéance du délai. Une
 * nature à une seule personne peut être approuvée par qui l'a proposée. Un rejet, par toute personne du rôle, clôt
 * l'opération.
 *
 * @param objet      référence de ce sur quoi porte l'opération (ex. {@code certificat:signatures.1f})
 * @param parametres valeurs nécessaires à l'exécution (codes, numéros ; jamais de renseignement personnel)
 */
public record OperationSensible(UUID id, NatureOperation nature, String objet, Map<String, String> parametres, Proposition proposition,
                                EtatOperation etat, Optional<Decision> decision) {

    public record Proposition(Decideur par, Instant le) {
        public Proposition {
            Objects.requireNonNull(par, "proposeur");
            Objects.requireNonNull(le, "date de proposition");
        }
    }

    public record Decision(Decideur par, Instant le) {
        public Decision {
            Objects.requireNonNull(par, "décideur");
            Objects.requireNonNull(le, "date de décision");
        }
    }

    public OperationSensible {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(nature, "nature");
        Objects.requireNonNull(objet, "objet");
        Objects.requireNonNull(proposition, "proposition");
        Objects.requireNonNull(etat, "état");
        Objects.requireNonNull(decision, "décision");
        parametres = Map.copyOf(parametres);
    }

    /** @param roles rôles du proposeur */
    public static OperationSensible proposer(UUID id, NatureOperation nature, String objet, Map<String, String> parametres,
                                             Proposition proposition, Set<String> roles) {
        exigerRole(nature, roles);
        return new OperationSensible(id, nature, objet, parametres, proposition, EtatOperation.PROPOSEE, Optional.empty());
    }

    public Instant expireLe() {
        return proposition.le().plus(nature.delai());
    }

    /** Vrai si l'opération attend encore une décision mais que son délai est échu : elle ne peut plus être décidée. */
    public boolean estExpiree(Instant maintenant) {
        return etat == EtatOperation.PROPOSEE && !maintenant.isBefore(expireLe());
    }

    /** @param roles rôles de l'approbateur */
    public OperationSensible approuver(Decision decision, Set<String> roles) {
        exigerOuverte(decision.le());
        exigerRole(nature, roles);
        if (nature.exigeDoubleControle() && decision.par().equals(proposition.par())) {
            throw new ControleRefuse.MemePersonne();
        }
        return decider(EtatOperation.APPROUVEE, decision);
    }

    /** @param roles rôles de qui rejette (le proposeur peut retirer sa proposition) */
    public OperationSensible rejeter(Decision decision, Set<String> roles) {
        exigerOuverte(decision.le());
        exigerRole(nature, roles);
        return decider(EtatOperation.REJETEE, decision);
    }

    private void exigerOuverte(Instant le) {
        if (etat != EtatOperation.PROPOSEE) {
            throw new ControleRefuse.DejaDecidee();
        }
        if (!le.isBefore(expireLe())) {
            throw new ControleRefuse.Expiree();
        }
    }

    private static void exigerRole(NatureOperation nature, Set<String> roles) {
        if (!roles.contains(nature.roleRequis())) {
            throw new ControleRefuse.HabilitationInsuffisante(nature.roleRequis());
        }
    }

    private OperationSensible decider(EtatOperation suivant, Decision d) {
        return new OperationSensible(id, nature, objet, parametres, proposition, suivant, Optional.of(d));
    }

    public String reference() {
        return "operation:" + id;
    }
}
