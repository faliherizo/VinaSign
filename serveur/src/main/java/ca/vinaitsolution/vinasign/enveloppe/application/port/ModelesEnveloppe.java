package ca.vinaitsolution.vinasign.enveloppe.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Modèles d'enveloppe d'une organisation (VS-062), chaque version conservée telle qu'enregistrée. */
public interface ModelesEnveloppe {

    /**
     * Ajoute une version, la première ou la suivante.
     *
     * @param auteur référence de l'acteur qui l'enregistre
     * @throws ca.vinaitsolution.vinasign.enveloppe.domain.ModeleModifie si cette version existe déjà
     */
    void ajouter(ModeleEnveloppe modele, String auteur);

    /** Dernière version du modèle, s'il appartient à l'organisation. */
    Optional<ModeleEnveloppe> dernier(IdentifiantOrganisation organisation, UUID id);

    /** Version donnée du modèle, s'il appartient à l'organisation. */
    Optional<ModeleEnveloppe> version(IdentifiantOrganisation organisation, UUID id, int version);

    /** Dernière version de chaque modèle de l'organisation, par nom. */
    List<ModeleEnveloppe> derniers(IdentifiantOrganisation organisation);
}
