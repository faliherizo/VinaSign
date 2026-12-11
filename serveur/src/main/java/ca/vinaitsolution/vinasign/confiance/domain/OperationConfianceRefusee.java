package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/**
 * Opération de la console d'exploitation refusée par les services de confiance ou par la plateforme (VS-156, VS-174) :
 * le code stable rendu par les services devient le type du problème, sans relayer leur message interne.
 */
public final class OperationConfianceRefusee extends ErreurMetier {

    private OperationConfianceRefusee(Nature nature, String type, String message) {
        super(nature, type, message);
    }

    /** Plateforme sans services de confiance ({@code vinasign.confiance.console.actif}) : rien à superviser ni à décider. */
    public static OperationConfianceRefusee consoleInactive() {
        return new OperationConfianceRefusee(Nature.INTROUVABLE, "console-confiance-inactive",
                "Les services de confiance ne sont pas raccordés à cette plateforme.");
    }

    public static OperationConfianceRefusee introuvable() {
        return new OperationConfianceRefusee(Nature.INTROUVABLE, "confiance-introuvable", "Aucun élément sous cet identifiant.");
    }

    public static OperationConfianceRefusee habilitationInsuffisante() {
        return new OperationConfianceRefusee(Nature.INTERDIT, "habilitation-insuffisante",
                "Votre habilitation aux services de confiance ne permet pas cette opération.");
    }

    /** Double contrôle : la personne qui confirme doit différer de celle qui a demandé. */
    public static OperationConfianceRefusee memePersonne() {
        return new OperationConfianceRefusee(Nature.INTERDIT, "meme-personne", "Une seconde personne doit confirmer cette opération.");
    }

    public static OperationConfianceRefusee dejaDecidee() {
        return new OperationConfianceRefusee(Nature.CONFLIT, "operation-deja-decidee", "Cette opération a déjà été décidée.");
    }

    public static OperationConfianceRefusee revocationRefusee() {
        return new OperationConfianceRefusee(Nature.INVALIDE, "revocation-refusee",
                "La révocation est refusée : vérifiez le certificat, le motif et la date de compromission.");
    }

    public static OperationConfianceRefusee parametresInvalides() {
        return new OperationConfianceRefusee(Nature.INVALIDE, "parametres-confiance-invalides", "Les paramètres de l'opération sont invalides.");
    }

    /** Fichier déposé qui n'est pas un export du journal lisible (format inconnu, champ absent ou invalide). */
    public static OperationConfianceRefusee exportIllisible() {
        return new OperationConfianceRefusee(Nature.INVALIDE, "export-journal-illisible",
                "Ce fichier n'est pas un export du journal lisible : déposez le fichier produit par l'export signé.");
    }

    public static OperationConfianceRefusee exportTropVolumineux() {
        return new OperationConfianceRefusee(Nature.INVALIDE, "export-journal-trop-volumineux",
                "L'export dépasse la taille admise : exportez un extrait plus court.");
    }

    /** VinaSign Time n'a pas scellé l'export (horloge hors tolérance, module indisponible) : à réessayer. */
    public static OperationConfianceRefusee horodatageIndisponible() {
        return new OperationConfianceRefusee(Nature.CONFLIT, "horodatage-indisponible",
                "VinaSign Time n'a pas pu sceller l'export ; réessayez dans quelques minutes.");
    }

    /** Traduit le code stable d'un refus des services de confiance ; un code inconnu reste un refus générique. */
    public static OperationConfianceRefusee deCode(String code) {
        return switch (code == null ? "" : code) {
            case "introuvable" -> introuvable();
            case "habilitation-insuffisante" -> habilitationInsuffisante();
            case "meme-personne" -> memePersonne();
            case "deja-decidee" -> dejaDecidee();
            case "revocation-refusee" -> revocationRefusee();
            case "export-illisible" -> exportIllisible();
            case "export-trop-volumineux" -> exportTropVolumineux();
            case "horodatage-indisponible" -> horodatageIndisponible();
            default -> parametresInvalides();
        };
    }
}
