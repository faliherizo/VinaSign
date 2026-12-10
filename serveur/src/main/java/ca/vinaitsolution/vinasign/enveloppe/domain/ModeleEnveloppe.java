package ca.vinaitsolution.vinasign.enveloppe.domain;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Modèle d'enveloppe d'une organisation (VS-062) : mode, rôles et champs réutilisables. Une version est immuable ;
 * réviser produit la version suivante, si bien qu'une enveloppe créée d'un modèle garde la version qui l'a préparée.
 *
 * @param mode code du référentiel {@code mode-enveloppe}
 */
public record ModeleEnveloppe(UUID id, IdentifiantOrganisation organisation, int version, String nom, String mode,
                              List<RoleModele> roles, List<ChampModele> champs, Instant creeLe) {

    static final int ROLES_MAX = 50;
    static final int CHAMPS_MAX = 500;

    public ModeleEnveloppe {
        if (id == null || organisation == null || creeLe == null || version < 1) {
            throw new IllegalArgumentException("Modèle incomplet.");
        }
        nom = texte(nom, 200, "Le nom du modèle est requis (200 caractères au plus).");
        mode = texte(mode, 30, "Le mode du modèle est requis.");
        roles = roles == null ? List.of() : List.copyOf(roles);
        champs = champs == null ? List.of() : List.copyOf(champs);
        exigerRoles(roles);
        exigerChamps(roles, champs);
    }

    public static ModeleEnveloppe creer(UUID id, IdentifiantOrganisation organisation, String nom, String mode, List<RoleModele> roles,
                                        List<ChampModele> champs, Instant le) {
        return new ModeleEnveloppe(id, organisation, 1, nom, mode, roles, champs, le);
    }

    /** Version suivante ; celle-ci reste telle quelle pour les enveloppes déjà préparées. */
    public ModeleEnveloppe reviser(String nouveauNom, String nouveauMode, List<RoleModele> nouveauxRoles, List<ChampModele> nouveauxChamps,
                                   Instant le) {
        return new ModeleEnveloppe(id, organisation, version + 1, nouveauNom, nouveauMode, nouveauxRoles, nouveauxChamps, le);
    }

    static String texte(String valeur, int longueurMax, String message) {
        String epure = valeur == null ? "" : valeur.strip();
        if (epure.isEmpty() || epure.length() > longueurMax) {
            throw new SaisieInvalide("modele-invalide", message);
        }
        return epure;
    }

    private static void exigerRoles(List<RoleModele> roles) {
        Set<String> codes = new HashSet<>();
        if (roles.isEmpty() || roles.size() > ROLES_MAX || !roles.stream().allMatch(r -> codes.add(r.code()))) {
            throw new SaisieInvalide("modele-invalide", "De 1 à " + ROLES_MAX + " rôles, chacun désigné une seule fois.");
        }
    }

    private static void exigerChamps(List<RoleModele> roles, List<ChampModele> champs) {
        if (champs.size() > CHAMPS_MAX) {
            throw new SaisieInvalide("modele-invalide", "Au plus " + CHAMPS_MAX + " champs par modèle.");
        }
        Set<String> codes = new HashSet<>(roles.stream().map(RoleModele::code).toList());
        champs.stream().filter(c -> !codes.contains(c.role())).findFirst().ifPresent(c -> {
            throw new SaisieInvalide("role-inconnu", "Le champ « " + c.libelle() + " » est assigné au rôle « " + c.role() + " », absent du modèle.");
        });
    }
}
