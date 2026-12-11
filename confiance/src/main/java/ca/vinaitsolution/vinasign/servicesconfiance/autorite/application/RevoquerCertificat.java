package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InscriptionRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.JournalDesRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.MotifsRevocation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ChangementStatut;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.MotifRevocation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueRevocation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.RevocationRefusee;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Révocation, suspension et levée de suspension d'un certificat émis (VS-174). Chaque changement est inscrit au
 * registre — l'OCSP le répond aussitôt, le registre étant sa seule source —, consigné avec l'opération sensible qui l'a
 * décidé (VS-156), puis porté par une CRL publiée sans attendre la fin de la période (procédure d'urgence).
 */
public class RevoquerCertificat {

    /** Certificat visé : AC émettrice et numéro de série. */
    public record Cible(String autorite, BigInteger numero) {
    }

    private final ConsulterCertificat registre;
    private final InscriptionRevocations inscription;
    private final MotifsRevocation motifs;
    private final Suites suites;

    /** CRL d'urgence, journal et horloge. */
    public record Suites(PublierCrl crl, JournalDesRevocations journal, Clock horloge) {
    }

    public RevoquerCertificat(ConsulterCertificat registre, InscriptionRevocations inscription, MotifsRevocation motifs, Suites suites) {
        this.registre = registre;
        this.inscription = inscription;
        this.motifs = motifs;
        this.suites = suites;
    }

    /**
     * Refuse, avant toute proposition, une révocation impossible : certificat inconnu, motif inactif, déjà révoqué, date
     * de compromission manquante, superflue ou future.
     */
    public void verifierRevocation(Cible cible, String motif, Optional<Instant> compromission) {
        OptionalInt actuel = actuel(cible);
        MotifRevocation m = motif(motif);
        PolitiqueRevocation.exigerRevocable(actuel, m);
        PolitiqueRevocation.exigerDateCompromission(m, compromission, suites.horloge().instant());
    }

    public void verifierSuspension(Cible cible) {
        PolitiqueRevocation.exigerSuspendable(actuel(cible));
    }

    public void verifierLevee(Cible cible) {
        PolitiqueRevocation.exigerSuspendu(actuel(cible));
    }

    public void revoquer(Cible cible, String motif, Optional<Instant> compromission, String operation) {
        OptionalInt actuel = actuel(cible);
        MotifRevocation m = motif(motif);
        Instant maintenant = suites.horloge().instant();
        PolitiqueRevocation.exigerRevocable(actuel, m);
        PolitiqueRevocation.exigerDateCompromission(m, compromission, maintenant);
        ChangementStatut changement = new ChangementStatut(m.code(), maintenant, compromission);
        changer(cible, changement, operation, () -> inscription.inscrire(cible.autorite(), cible.numero(), changement, actuel));
    }

    public void suspendre(Cible cible, String operation) {
        OptionalInt actuel = actuel(cible);
        PolitiqueRevocation.exigerSuspendable(actuel);
        ChangementStatut changement = new ChangementStatut(motifs.suspension().code(), suites.horloge().instant(), Optional.empty());
        changer(cible, changement, operation, () -> inscription.inscrire(cible.autorite(), cible.numero(), changement, actuel));
    }

    public void lever(Cible cible, String operation) {
        PolitiqueRevocation.exigerSuspendu(actuel(cible));
        ChangementStatut changement = new ChangementStatut("levee-suspension", suites.horloge().instant(), Optional.empty());
        changer(cible, changement, operation, () -> inscription.lever(cible.autorite(), cible.numero()));
    }

    /**
     * Le changement inscrit et consigné est acquis : l'OCSP le répond déjà. Une CRL d'urgence qui échoue ne le défait pas
     * — la publication périodique le portera dans le délai de la politique — et son échec est consigné.
     */
    private void changer(Cible cible, ChangementStatut changement, String operation, Runnable ecriture) {
        ecriture.run();
        suites.journal().statutChange(cible.autorite(), cible.numero(), changement, operation);
        try {
            suites.crl().publierEnUrgence(cible.autorite());
        } catch (RuntimeException echec) {
            suites.journal().crlUrgenteDifferee(cible.autorite(), echec.getClass().getSimpleName());
        }
    }

    private OptionalInt actuel(Cible cible) {
        EtatCertificat etat = registre.etat(cible.autorite(), cible.numero())
                .orElseThrow(() -> new RevocationRefusee("Certificat inconnu du registre de l'AC « " + cible.autorite() + " »."));
        return etat.revocation().map(r -> OptionalInt.of(r.codeCrl())).orElse(OptionalInt.empty());
    }

    private MotifRevocation motif(String code) {
        return motifs.actif(code).orElseThrow(() -> new RevocationRefusee("Motif de révocation inconnu ou inactif : « " + code + " »."));
    }
}
