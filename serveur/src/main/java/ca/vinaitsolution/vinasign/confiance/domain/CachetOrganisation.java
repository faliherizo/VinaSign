package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Cachet d'une organisation émis par l'AC Vina (VS-171) : demandé à la vérification de l'organisation, sa clé est
 * générée dans le module de la plateforme et sa demande déposée à l'autorité d'enregistrement, où un opérateur distinct
 * du demandeur l'approuve ou la refuse. Avant l'échéance, un renouvellement est demandé ; à son émission, le cachet
 * précédent est remplacé. Chaque étape n'est permise que depuis la précédente.
 *
 * @param origine ce qui est demandé et par qui
 * @param suivi   ce que l'autorité d'enregistrement a répondu jusqu'ici
 */
public record CachetOrganisation(UUID id, Origine origine, EtatCachet etat, Suivi suivi) {

    /**
     * @param demandeur référence opaque de qui a vérifié l'organisation (jamais un nom ni un courriel)
     */
    public record Origine(IdentifiantOrganisation organisation, String sujet, String demandeur, Instant le) {

        public Origine {
            Objects.requireNonNull(organisation, "organisation");
            Objects.requireNonNull(le, "le");
            if (sujet == null || sujet.isBlank() || demandeur == null || demandeur.isBlank()) {
                throw new IllegalArgumentException("Demande de cachet sans sujet ou sans demandeur.");
            }
        }
    }

    /** Demande déposée à l'autorité d'enregistrement, certificat délivré, motif de refus : chacun à son étape. */
    public record Suivi(Optional<UUID> demande, Optional<CertificatCachet> certificat, Optional<String> motif) {

        public static final Suivi VIDE = new Suivi(Optional.empty(), Optional.empty(), Optional.empty());

        public Suivi {
            Objects.requireNonNull(demande, "demande");
            Objects.requireNonNull(certificat, "certificat");
            Objects.requireNonNull(motif, "motif");
        }
    }

    public CachetOrganisation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(origine, "origine");
        Objects.requireNonNull(etat, "etat");
        Objects.requireNonNull(suivi, "suivi");
    }

    public static CachetOrganisation demander(UUID id, Origine origine) {
        return new CachetOrganisation(id, origine, EtatCachet.A_DEPOSER, Suivi.VIDE);
    }

    /** Étiquette de la clé dans le module : propre à ce cachet, un renouvellement a sa propre clé. */
    public String etiquette() {
        return "cachet-" + id;
    }

    public IdentifiantOrganisation organisation() {
        return origine.organisation();
    }

    public CachetOrganisation deposer(UUID demande) {
        exiger(EtatCachet.A_DEPOSER);
        return new CachetOrganisation(id, origine, EtatCachet.DEPOSE, new Suivi(Optional.of(demande), Optional.empty(), Optional.empty()));
    }

    public CachetOrganisation emettre(CertificatCachet certificat) {
        exiger(EtatCachet.DEPOSE);
        return new CachetOrganisation(id, origine, EtatCachet.EMIS, new Suivi(suivi.demande(), Optional.of(certificat), Optional.empty()));
    }

    public CachetOrganisation refuser(String motif) {
        exiger(EtatCachet.DEPOSE);
        return new CachetOrganisation(id, origine, EtatCachet.REFUSE, new Suivi(suivi.demande(), Optional.empty(), Optional.of(motif)));
    }

    public CachetOrganisation remplacer() {
        exiger(EtatCachet.EMIS);
        return new CachetOrganisation(id, origine, EtatCachet.REMPLACE, suivi);
    }

    /** Émis et à moins du préavis de son échéance (ou déjà échu). */
    public boolean estAEcheance(Instant maintenant, Duration preavis) {
        return etat == EtatCachet.EMIS && !maintenant.plus(preavis).isBefore(suivi.certificat().orElseThrow().expireLe());
    }

    /** Demande du cachet qui succédera à celui-ci : même organisation et même sujet, clé neuve. */
    public CachetOrganisation renouvellement(UUID nouveau, String demandeur, Instant le) {
        exiger(EtatCachet.EMIS);
        return demander(nouveau, new Origine(origine.organisation(), origine.sujet(), demandeur, le));
    }

    private void exiger(EtatCachet attendu) {
        if (etat != attendu) {
            throw new TransitionCachetRefusee(etat, attendu);
        }
    }
}
