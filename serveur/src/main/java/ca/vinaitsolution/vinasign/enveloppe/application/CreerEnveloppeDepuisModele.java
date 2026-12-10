package ca.vinaitsolution.vinasign.enveloppe.application;

import ca.vinaitsolution.vinasign.enveloppe.application.dto.VueEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ChampModele;
import ca.vinaitsolution.vinasign.enveloppe.domain.IdentifiantEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.RoleModele;
import ca.vinaitsolution.vinasign.enveloppe.domain.SaisieInvalide;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Enveloppe en brouillon préparée par un modèle (VS-062) : mode du modèle, un signataire par rôle (ordre, type et niveau
 * du rôle) et les champs du modèle assignés à ces signataires. Reste à déposer le document puis à envoyer. La version
 * appliquée est consignée au journal de l'enveloppe.
 */
public class CreerEnveloppeDepuisModele {

    /** Personne qui tient un rôle du modèle. */
    public record Personne(String role, String nom, String courriel, String langue, String sujetExterne, String telephone) {
    }

    /**
     * @param version version du modèle ; nulle : la dernière
     */
    public record Demande(UUID modele, Integer version, String referenceExterne, Instant expireLe, String juridiction, List<Personne> personnes) {
    }

    static final String EVENEMENT = "modele-applique";

    private final ConsulterModeles modeles;
    private final CreerEnveloppe creation;
    private final DefinirSignataires signataires;
    private final DefinirChamps champs;
    private final ServicesEnveloppe services;

    public CreerEnveloppeDepuisModele(ConsulterModeles modeles, CreerEnveloppe creation, DefinirSignataires signataires, DefinirChamps champs,
                                      ServicesEnveloppe services) {
        this.modeles = modeles;
        this.creation = creation;
        this.signataires = signataires;
        this.champs = champs;
        this.services = services;
    }

    public VueEnveloppe executer(Demande d) {
        ModeleEnveloppe modele = modeles.consulter(d.modele(), d.version());
        Map<String, Personne> parRole = parRole(modele, d.personnes());
        VueEnveloppe creee = creation.executer(new CreerEnveloppe.Demande(d.referenceExterne(), modele.mode(), d.expireLe(), d.juridiction()));
        IdentifiantEnveloppe id = new IdentifiantEnveloppe(creee.id());
        List<DefinirSignataires.Demande> demandes = modele.roles().stream().map(r -> signataire(r, parRole.get(r.code()))).toList();
        VueEnveloppe avecSignataires = signataires.executer(id, demandes);
        Map<String, UUID> signataireDuRole = new HashMap<>();
        for (int i = 0; i < modele.roles().size(); i++) {
            signataireDuRole.put(modele.roles().get(i).code(), avecSignataires.signataires().get(i).id());
        }
        champs.executer(id, modele.champs().stream().map(c -> champ(c, signataireDuRole.get(c.role()))).toList());
        services.consigner(services.trouver(id), EVENEMENT, Map.of("modele", modele.id().toString(), "version", String.valueOf(modele.version())));
        return avecSignataires;
    }

    private static Map<String, Personne> parRole(ModeleEnveloppe modele, List<Personne> personnes) {
        Map<String, Personne> parRole = new HashMap<>();
        for (Personne p : personnes == null ? List.<Personne>of() : personnes) {
            if (modele.roles().stream().noneMatch(r -> r.code().equals(p.role()))) {
                throw new SaisieInvalide("role-inconnu", "Le rôle « " + p.role() + " » n'existe pas dans ce modèle.");
            }
            if (parRole.putIfAbsent(p.role(), p) != null) {
                throw new SaisieInvalide("role-en-double", "Le rôle « " + p.role() + " » est attribué deux fois.");
            }
        }
        modele.roles().stream().filter(r -> !parRole.containsKey(r.code())).findFirst().ifPresent(r -> {
            throw new SaisieInvalide("role-sans-signataire", "Le rôle « " + r.code() + " » attend son signataire.");
        });
        return parRole;
    }

    private static DefinirSignataires.Demande signataire(RoleModele r, Personne p) {
        return new DefinirSignataires.Demande(p.nom(), p.courriel(), p.langue(), r.type(), r.ordre(), p.sujetExterne(), p.telephone(), r.niveau());
    }

    private static DefinirChamps.Demande champ(ChampModele c, UUID signataire) {
        return new DefinirChamps.Demande(signataire, c.type(), c.libelle(), c.page(), c.x(), c.y(), c.largeur(), c.hauteur(), c.obligatoire());
    }
}
