package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Étape du script : ce qui est fait, par quel rôle, avec quels paramètres (profil, sujet, demande de certificat…).
 *
 * @param code       code unique dans le script
 * @param libelle    ce que l'étape accomplit, lu à voix haute
 * @param nature     action de l'outil, ou constat manuel
 * @param role       rôle qui l'exécute
 * @param parametres paramètres de l'action
 */
public record EtapeScript(String code, String libelle, NatureEtape nature, String role, Map<String, String> parametres) {

    public EtapeScript {
        Codes.code(code, "Code d'étape");
        libelle = Codes.texte(libelle, "Libellé de l'étape " + code);
        Objects.requireNonNull(nature, "nature");
        Codes.code(role, "Rôle de l'étape " + code);
        parametres = java.util.Collections.unmodifiableSortedMap(new TreeMap<>(Objects.requireNonNull(parametres, "paramètres")));
    }

    public String parametre(String nom) {
        String valeur = parametres.get(nom);
        if (valeur == null || valeur.isBlank()) {
            throw new CeremonieRefusee("Étape " + code + " : paramètre « " + nom + " » absent.");
        }
        return valeur;
    }
}
