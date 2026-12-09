package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Script d'une cérémonie (VS-154) : étapes ordonnées et rôle témoin. Son empreinte lie une production à la répétition
 * à blanc du même script.
 *
 * @param code       code du script (ex. creation-racine)
 * @param version    version du script
 * @param roleTemoin rôle des témoins, qui attestent chaque étape
 * @param etapes     étapes, dans l'ordre
 */
public record ScriptCeremonie(String code, String version, String roleTemoin, List<EtapeScript> etapes) {

    public ScriptCeremonie {
        Codes.code(code, "Code du script");
        Codes.code(version, "Version du script");
        Codes.code(roleTemoin, "Rôle témoin");
        etapes = List.copyOf(etapes);
        if (etapes.isEmpty()) {
            throw new CeremonieRefusee("Un script compte au moins une étape.");
        }
        if (new HashSet<>(etapes.stream().map(EtapeScript::code).toList()).size() != etapes.size()) {
            throw new CeremonieRefusee("Deux étapes du script portent le même code.");
        }
        if (etapes.stream().anyMatch(e -> e.role().equals(roleTemoin))) {
            throw new CeremonieRefusee("Le témoin atteste ; il n'exécute aucune étape.");
        }
    }

    /** Rôles à pourvoir : ceux des étapes et le témoin. */
    public Set<String> rolesRequis() {
        Set<String> roles = etapes.stream().map(EtapeScript::role).collect(Collectors.toCollection(java.util.TreeSet::new));
        roles.add(roleTemoin);
        return roles;
    }

    /** SHA-256 de la forme canonique : code, version, témoin, puis chaque étape et ses paramètres triés. */
    public String empreinte() {
        StringBuilder canonique = new StringBuilder(code).append('|').append(version).append('|').append(roleTemoin);
        for (EtapeScript e : etapes) {
            canonique.append('\n').append(e.code()).append('|').append(e.nature()).append('|').append(e.role()).append('|')
                    .append(e.libelle()).append('|').append(e.parametres());
        }
        return sha256(canonique.toString());
    }

    static String sha256(String texte) {
        return HexFormat.of().formatHex(condenseur("SHA-256").digest(texte.getBytes(StandardCharsets.UTF_8)));
    }

    static MessageDigest condenseur(String algorithme) {
        try {
            return MessageDigest.getInstance(algorithme);
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("Condensé " + algorithme + " indisponible.", absent);
        }
    }
}
