package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.confiance.application.port.AlertesCachet;
import ca.vinaitsolution.vinasign.confiance.application.port.AutoriteEnregistrement;
import ca.vinaitsolution.vinasign.confiance.application.port.AutoriteEnregistrement.Approuvee;
import ca.vinaitsolution.vinasign.confiance.application.port.AutoriteEnregistrement.EnAttente;
import ca.vinaitsolution.vinasign.confiance.application.port.AutoriteEnregistrement.Refusee;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetDevance;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.ModuleCachets;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * Tâche du cycle de vie des cachets d'organisation (VS-171), à chaque passage :
 * <ol>
 * <li>les cachets demandés : clé générée dans le module, demande PKCS#10 déposée à l'autorité d'enregistrement ;</li>
 * <li>les demandes déposées : certificat délivré installé auprès de sa clé (le cachet qu'il renouvelle est remplacé),
 * ou refus enregistré et signalé ;</li>
 * <li>les cachets émis à moins du préavis de leur échéance : renouvellement demandé, au nom de la plateforme ;</li>
 * <li>les cachets émis à moins du délai d'alerte sans successeur émis : alerte.</li>
 * </ol>
 * Un échec sur un cachet est signalé et n'arrête pas les autres ; il est repris au passage suivant. Une seconde réplique
 * qui traite le même cachet en même temps est écartée à l'enregistrement de l'étape ({@link CachetDevance}).
 */
public class SuivreCachetsOrganisation {

    public static final String DEMANDEUR_RENOUVELLEMENT = "plateforme-renouvellement";

    /** Préavis de renouvellement et délai d'alerte avant l'échéance (le second plus court que le premier). */
    public record Delais(Duration renouvellement, Duration alerte) {
    }

    /** Module des clés et autorité d'enregistrement. */
    public record Services(ModuleCachets module, AutoriteEnregistrement autorite) {
    }

    /** Identifiants des renouvellements et horloge. */
    public record Outils(GenerateurIdentifiant identifiants, Clock horloge) {
    }

    private final CachetsOrganisation cachets;
    private final Services services;
    private final AlertesCachet alertes;
    private final Delais delais;
    private final GenerateurIdentifiant identifiants;
    private final Clock horloge;

    public SuivreCachetsOrganisation(CachetsOrganisation cachets, Services services, AlertesCachet alertes, Delais delais,
                                     Outils outils) {
        this.cachets = cachets;
        this.services = services;
        this.alertes = alertes;
        this.delais = delais;
        this.identifiants = outils.identifiants();
        this.horloge = outils.horloge();
    }

    public void executer() {
        cachets.parEtat(EtatCachet.A_DEPOSER).forEach(c -> traiter(c, this::deposer));
        cachets.parEtat(EtatCachet.DEPOSE).forEach(c -> traiter(c, this::suivre));
        Instant maintenant = horloge.instant();
        cachets.emisSansSuccesseurAvant(maintenant.plus(delais.renouvellement())).forEach(c -> traiter(c, this::renouveler));
        cachets.parEtat(EtatCachet.EMIS).stream().filter(c -> c.estAEcheance(maintenant, delais.alerte())).forEach(alertes::echeance);
    }

    private void traiter(CachetOrganisation cachet, Consumer<CachetOrganisation> etape) {
        try {
            etape.accept(cachet);
        } catch (CachetDevance devance) {
            // Une autre réplique a fait avancer ce cachet : rien à signaler, il est déjà traité.
        } catch (RuntimeException echec) {
            alertes.echec(cachet, echec);
        }
    }

    private void deposer(CachetOrganisation cachet) {
        byte[] demande = services.module().demander(cachet.etiquette(), cachet.origine().sujet());
        cachets.avancer(cachet, cachet.deposer(services.autorite().deposer(cachet.origine().sujet(), demande, cachet.origine().demandeur())));
    }

    private void suivre(CachetOrganisation cachet) {
        switch (services.autorite().consulter(cachet.suivi().demande().orElseThrow())) {
            case Approuvee a -> emettre(cachet, a);
            case Refusee r -> {
                CachetOrganisation refuse = cachet.refuser(r.motif());
                cachets.avancer(cachet, refuse);
                alertes.refuse(refuse);
            }
            case EnAttente attente -> {
                // En attente d'un opérateur : rien à faire avant le prochain passage.
            }
        }
    }

    private void emettre(CachetOrganisation cachet, Approuvee approuvee) {
        services.module().installer(cachet.etiquette(), approuvee.certificat().der());
        cachets.avancer(cachet, cachet.emettre(approuvee.certificat()));
        cachets.emisDe(cachet.organisation()).stream().filter(c -> !c.id().equals(cachet.id()))
                .forEach(precedent -> cachets.avancer(precedent, precedent.remplacer()));
    }

    private void renouveler(CachetOrganisation cachet) {
        cachets.ajouter(cachet.renouvellement(identifiants.suivant(), DEMANDEUR_RENOUVELLEMENT, horloge.instant()));
    }
}
