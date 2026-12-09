package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Émission individuelle sans opérateur (VS-173, VS-ADR-012) : un profil ouvert à cette émission pour l'AC, un niveau
 * d'assurance accepté, une vérification d'identité récente. La liste des profils est distincte de celle de
 * l'enregistrement à deux personnes : ouvrir un profil à l'un ne l'ouvre pas à l'autre.
 *
 * @param admissibles profils d'entité finale émis sur identité vérifiée, par AC
 * @param assurances  niveaux d'assurance acceptés (codes du fournisseur d'identité)
 * @param fraicheur   ancienneté maximale de la vérification d'identité
 */
public record PolitiqueIndividuelle(Map<String, Set<String>> admissibles, Set<String> assurances, Duration fraicheur) {

    public PolitiqueIndividuelle {
        admissibles = Map.copyOf(admissibles);
        assurances = Set.copyOf(assurances);
        Objects.requireNonNull(fraicheur, "fraîcheur");
        if (fraicheur.isNegative() || fraicheur.isZero()) {
            throw new IllegalArgumentException("Émission individuelle : fraîcheur de l'attestation strictement positive attendue.");
        }
    }

    public ObjetDemande exigerAdmissible(ObjetDemande objet, AttestationIdentite attestation, Instant maintenant) {
        if (!admissibles.getOrDefault(objet.autorite(), Set.of()).contains(objet.profil())) {
            throw new ObjetInadmissible(objet.autorite(), objet.profil());
        }
        if (!assurances.contains(attestation.assurance())) {
            throw new AttestationIrrecevable("Niveau d'assurance « " + attestation.assurance() + " » non accepté pour un certificat individuel.");
        }
        if (attestation.verifieeLe().isAfter(maintenant)) {
            throw new AttestationIrrecevable("Vérification d'identité datée dans le futur.");
        }
        if (attestation.verifieeLe().plus(fraicheur).isBefore(maintenant)) {
            throw new AttestationIrrecevable("Vérification d'identité trop ancienne : une nouvelle vérification est requise.");
        }
        return objet;
    }
}
