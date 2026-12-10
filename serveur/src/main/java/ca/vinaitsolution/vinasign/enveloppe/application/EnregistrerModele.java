package ca.vinaitsolution.vinasign.enveloppe.application;

import ca.vinaitsolution.vinasign.enveloppe.application.port.ModelesEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ChampModele;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleIntrouvable;
import ca.vinaitsolution.vinasign.enveloppe.domain.RoleModele;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import java.util.List;
import java.util.UUID;

/**
 * Création et révision d'un modèle d'enveloppe de l'organisation de l'appelant (VS-062). Mode, types de signataire,
 * niveaux et types de champ sont validés contre leurs référentiels ; une révision ajoute une version.
 */
public class EnregistrerModele {

    /** Modèle demandé. */
    public record Demande(String nom, String mode, List<RoleModele> roles, List<ChampModele> champs) {
    }

    static final CodeReferentiel MODES = new CodeReferentiel("mode-enveloppe");
    static final CodeReferentiel TYPES_SIGNATAIRE = new CodeReferentiel("type-signataire");
    static final CodeReferentiel NIVEAUX = new CodeReferentiel("niveau-authentification");
    static final CodeReferentiel TYPES_CHAMP = new CodeReferentiel("type-champ");

    private final ServicesEnveloppe services;
    private final ModelesEnveloppe modeles;
    private final ExigerValeurReferentiel referentiel;

    public EnregistrerModele(ServicesEnveloppe services, ModelesEnveloppe modeles, ExigerValeurReferentiel referentiel) {
        this.services = services;
        this.modeles = modeles;
        this.referentiel = referentiel;
    }

    public ModeleEnveloppe creer(Demande d) {
        ModeleEnveloppe modele = ModeleEnveloppe.creer(services.identifiants().suivant(), services.appelant().organisation(), d.nom(), d.mode(),
                d.roles(), d.champs(), services.horloge().instant());
        return enregistrer(modele);
    }

    public ModeleEnveloppe reviser(UUID id, Demande d) {
        ModeleEnveloppe actuel = modeles.dernier(services.appelant().organisation(), id).orElseThrow(ModeleIntrouvable::new);
        return enregistrer(actuel.reviser(d.nom(), d.mode(), d.roles(), d.champs(), services.horloge().instant()));
    }

    private ModeleEnveloppe enregistrer(ModeleEnveloppe modele) {
        referentiel.executer(MODES, new CodeReferentiel(modele.mode()));
        for (RoleModele r : modele.roles()) {
            referentiel.executer(TYPES_SIGNATAIRE, new CodeReferentiel(r.type()));
            if (r.niveau() != null) {
                referentiel.executer(NIVEAUX, new CodeReferentiel(r.niveau()));
            }
        }
        modele.champs().stream().map(ChampModele::type).distinct().forEach(t -> referentiel.executer(TYPES_CHAMP, new CodeReferentiel(t)));
        modeles.ajouter(modele, services.acteur().courant().reference());
        return modele;
    }
}
