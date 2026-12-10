package ca.vinaitsolution.vinasign.commun.infrastructure.web;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Portées et rôles qu'une règle {@code @PreAuthorize} accorde, publiés au contrat OpenAPI ({@code x-portees},
 * {@code x-roles}, VS-111). Les tests d'intrusion INT-02 vérifient contre eux le moindre privilège, sans liste tenue
 * à la main ; un intégrateur y lit la portée à demander. Une clause niée ({@code !hasRole(...)}) ferme l'accès : elle n'est
 * pas publiée.
 */
record AutorisationDeclaree(Set<String> portees, Set<String> roles) {

    private static final Pattern PORTEE = Pattern.compile("(?<!!has(?:Any)?Authority\\(')SCOPE_([A-Za-z0-9_-]+)");
    private static final Pattern ROLES = Pattern.compile("(?<!!)has(?:Any)?Role\\(([^)]*)\\)");
    private static final Pattern TEXTE = Pattern.compile("'([^']+)'");

    AutorisationDeclaree {
        portees = Set.copyOf(portees);
        roles = Set.copyOf(roles);
    }

    /** Ce que la règle mentionne ; une règle absente ne mentionne rien. */
    static AutorisationDeclaree de(String regle) {
        Set<String> portees = new LinkedHashSet<>();
        Set<String> roles = new LinkedHashSet<>();
        if (regle != null) {
            Matcher p = PORTEE.matcher(regle);
            while (p.find()) {
                portees.add(p.group(1));
            }
            Matcher r = ROLES.matcher(regle);
            while (r.find()) {
                Matcher t = TEXTE.matcher(r.group(1));
                while (t.find()) {
                    roles.add(t.group(1));
                }
            }
        }
        return new AutorisationDeclaree(portees, roles);
    }
}
