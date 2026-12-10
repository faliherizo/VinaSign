package ca.vinaitsolution.vinasign.chiffrement.application;

import ca.vinaitsolution.vinasign.chiffrement.application.port.AleatoireCryptographique;
import ca.vinaitsolution.vinasign.chiffrement.application.port.ClesDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.application.port.CoffreDeCles;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationInaccessible;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationRevoquee;
import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.commun.application.port.JournalAudit;
import ca.vinaitsolution.vinasign.commun.application.port.OrganisationCourante;
import ca.vinaitsolution.vinasign.commun.domain.EvenementAudit;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Optional;

/**
 * L'organisation retient la clé de son coffre (VS-133, VS-ADR-014). La clé est d'abord éprouvée : une clé d'essai est
 * enveloppée puis déballée ; un échec ne change rien. Retenue, elle enveloppe une clé de données neuve, qui chiffre les
 * objets nouveaux, et ré-enveloppe les clés de données précédentes : les objets déjà écrits ne sont pas réécrits (WORM).
 * Une clé précédente dont le coffre refuse le déballage (révoquée) reste telle quelle.
 */
public class ConfigurerCleOrganisation {

    static final String ACTION = "cle-organisation-configuree";
    static final int TAILLE = 32;

    /** Clé retenue, vue de l'organisation : jamais la clé de données. */
    public record VueCle(String coffre, String uriCle, int version, java.time.Instant creeeLe) {

        static VueCle de(CleDeDonnees c) {
            return new VueCle(c.coffre(), c.uriCle(), c.version(), c.creeeLe());
        }
    }

    /** Organisation et acteur de la requête, journal d'audit, identifiants, horloge. */
    public record Contexte(OrganisationCourante organisation, ActeurCourant acteur, JournalAudit audit, GenerateurIdentifiant identifiants,
                           Clock horloge) {
    }

    private final ClesDeDonnees cles;
    private final CoffresDeCles coffres;
    private final AleatoireCryptographique aleatoire;
    private final ChiffrerObjets chiffrement;
    private final Contexte contexte;

    public ConfigurerCleOrganisation(ClesDeDonnees cles, CoffresDeCles coffres, AleatoireCryptographique aleatoire, ChiffrerObjets chiffrement,
                                     Contexte contexte) {
        this.cles = cles;
        this.coffres = coffres;
        this.aleatoire = aleatoire;
        this.chiffrement = chiffrement;
        this.contexte = contexte;
    }

    public Optional<VueCle> consulter() {
        return cles.active(organisation()).map(VueCle::de);
    }

    public VueCle configurer(String codeCoffre, String uriCle) {
        IdentifiantOrganisation o = organisation();
        CoffreDeCles coffre = coffres.coffre(codeCoffre);
        eprouver(coffre, uriCle);
        byte[] donnees = aleatoire.octets(TAILLE);
        int version = cles.active(o).map(CleDeDonnees::version).orElse(0) + 1;
        CleDeDonnees nouvelle = new CleDeDonnees(o, version, codeCoffre, uriCle, coffre.envelopper(uriCle, donnees), contexte.horloge().instant());
        cles.toutes(o).forEach(p -> reenvelopper(p, coffre, codeCoffre, uriCle));
        cles.ajouter(nouvelle);
        chiffrement.oublier(o);
        contexte.audit().consigner(new EvenementAudit(contexte.identifiants().suivant(), o, contexte.acteur().courant(), ACTION,
                codeCoffre + ":" + version, contexte.horloge().instant()));
        return VueCle.de(nouvelle);
    }

    private void eprouver(CoffreDeCles coffre, String uriCle) {
        try {
            coffre.verifierUri(uriCle);
            byte[] essai = aleatoire.octets(TAILLE);
            if (!MessageDigest.isEqual(essai, coffre.deballer(uriCle, coffre.envelopper(uriCle, essai)))) {
                throw new CleOrganisationInaccessible("Le coffre ne rend pas la clé d'essai qu'il a enveloppée.");
            }
        } catch (IllegalArgumentException | CleOrganisationRevoquee e) {
            throw new CleOrganisationInaccessible("Clé de l'organisation inaccessible : vérifier son adresse et l'accès accordé à VinaSign.");
        }
    }

    private void reenvelopper(CleDeDonnees precedente, CoffreDeCles coffre, String codeCoffre, String uriCle) {
        byte[] donnees;
        try {
            donnees = coffres.coffre(precedente.coffre()).deballer(precedente.uriCle(), precedente.enveloppee());
        } catch (CleOrganisationRevoquee | CleOrganisationInaccessible revoquee) {
            return;
        }
        cles.reenvelopper(precedente.reenvelopper(codeCoffre, uriCle, coffre.envelopper(uriCle, donnees)));
    }

    private IdentifiantOrganisation organisation() {
        return contexte.organisation().courante().orElseThrow(() -> new IllegalArgumentException("Organisation requise."));
    }
}
