package ca.vinaitsolution.vinasign.enveloppe.domain;

/**
 * Rôle d'un modèle (VS-062) : la place d'un signataire, remplie par une personne à chaque enveloppe.
 *
 * @param code   désignation du rôle dans le modèle (« employe », « gestionnaire »), unique dans le modèle
 * @param ordre  ordre de signature (1 à 100) ; deux rôles de même ordre signent en parallèle
 * @param type   code du référentiel {@code type-signataire}
 * @param niveau code du référentiel {@code niveau-authentification} exigé, ou nul
 */
public record RoleModele(String code, int ordre, String type, String niveau) {

    public RoleModele {
        code = ModeleEnveloppe.texte(code, 60, "Le code du rôle est requis (60 caractères au plus).");
        type = ModeleEnveloppe.texte(type, 60, "Le type de signataire du rôle est requis.");
        niveau = niveau == null || niveau.isBlank() ? null : niveau.strip();
        if (ordre < 1 || ordre > 100) {
            throw new SaisieInvalide("modele-invalide", "L'ordre de signature d'un rôle va de 1 à 100.");
        }
    }
}
