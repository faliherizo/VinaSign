package ca.vinaitsolution.vinasign.enveloppe.domain;

import java.util.UUID;

/** Champ d'un modèle (VS-062) : comme un champ d'enveloppe, mais assigné à un rôle plutôt qu'à un signataire. */
public record ChampModele(String role, String type, String libelle, int page, double x, double y, double largeur, double hauteur,
                          boolean obligatoire) {

    public ChampModele {
        role = ModeleEnveloppe.texte(role, 60, "Chaque champ du modèle désigne son rôle.");
        type = ModeleEnveloppe.texte(type, 30, "Chaque champ du modèle a un type.");
        libelle = ModeleEnveloppe.texte(libelle, 120, "Le libellé du champ est requis (120 caractères au plus).");
        if (page < 1) {
            throw new SaisieInvalide("modele-invalide", "La page commence à 1.");
        }
        if (!Champ.dansLaPage(x, largeur) || !Champ.dansLaPage(y, hauteur)) {
            throw new SaisieInvalide("modele-invalide", "Le champ « " + libelle + " » doit tenir dans la page (coordonnées normalisées de 0 à 1).");
        }
    }

    /** Le champ placé dans une enveloppe, pour le signataire qui tient ce rôle. */
    public Champ pour(UUID id, UUID signataire) {
        return new Champ(id, signataire, type, libelle, page, x, y, largeur, hauteur, obligatoire);
    }
}
