package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import java.util.Set;
import java.util.TreeSet;

/**
 * Personne présente, nommée au procès-verbal avec ses rôles. Son nom ne figure qu'au procès-verbal, jamais au journal
 * des opérations, qui ne reçoit que l'empreinte du procès-verbal.
 *
 * @param identifiant identifiant court dans la cérémonie
 * @param nom         nom tel qu'il signe le procès-verbal
 * @param roles       rôles tenus
 */
public record Participant(String identifiant, String nom, Set<String> roles) {

    public Participant {
        Codes.code(identifiant, "Identifiant de participant");
        nom = Codes.texte(nom, "Nom du participant " + identifiant);
        roles = java.util.Collections.unmodifiableSortedSet(new TreeSet<>(roles));
        if (roles.isEmpty()) {
            throw new CeremonieRefusee("Le participant " + identifiant + " ne tient aucun rôle.");
        }
        roles.forEach(r -> Codes.code(r, "Rôle"));
    }

    public boolean tient(String role) {
        return roles.contains(role);
    }
}
