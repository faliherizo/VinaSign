package ca.vinaitsolution.vinasign.chiffrement.application;

import ca.vinaitsolution.vinasign.chiffrement.application.port.AleatoireCryptographique;
import ca.vinaitsolution.vinasign.chiffrement.application.port.ClesDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationRevoquee;
import ca.vinaitsolution.vinasign.commun.application.port.ChiffrementObjets;
import ca.vinaitsolution.vinasign.commun.application.port.OrganisationCourante;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chiffrement d'enveloppe des objets (VS-133, VS-ADR-014). Une organisation sans clé de données écrit en clair, comme
 * avant ; avec une clé, chaque objet est chiffré sous sa version active. La clé déballée est gardée en mémoire au plus
 * {@code duree} : c'est le délai maximal entre la révocation chez l'organisation et le refus de lire. Un appel au coffre
 * par objet serait trop lent ; une durée nulle l'impose pourtant, au prix de la latence.
 */
public class ChiffrerObjets implements ChiffrementObjets {

    private record Deballee(byte[] cle, Instant expire) {
    }

    private record Version(IdentifiantOrganisation organisation, int version) {
    }

    private final OrganisationCourante organisation;
    private final ClesDeDonnees cles;
    private final CoffresDeCles coffres;
    private final AleatoireCryptographique aleatoire;
    private final Clock horloge;
    private final Duration duree;
    private final Map<Version, Deballee> deballees = new ConcurrentHashMap<>();

    /** Dépendances : organisation courante, clés enveloppées, coffres, aléatoire. */
    public record Sources(OrganisationCourante organisation, ClesDeDonnees cles, CoffresDeCles coffres, AleatoireCryptographique aleatoire) {
    }

    public ChiffrerObjets(Sources s, Clock horloge, Duration duree) {
        this.organisation = s.organisation();
        this.cles = s.cles();
        this.coffres = s.coffres();
        this.aleatoire = s.aleatoire();
        this.horloge = horloge;
        this.duree = duree;
    }

    @Override
    public byte[] chiffrer(String cle, byte[] clair) {
        Optional<CleDeDonnees> active = organisation.courante().flatMap(cles::active);
        if (active.isEmpty()) {
            return clair;
        }
        CleDeDonnees d = active.get();
        return ObjetChiffre.chiffrer(deballer(d), d.version(), aleatoire.octets(ObjetChiffre.NONCE), cle, clair);
    }

    @Override
    public byte[] dechiffrer(String cle, byte[] contenu) {
        if (!ObjetChiffre.estChiffre(contenu)) {
            return contenu;
        }
        IdentifiantOrganisation o = organisation.courante().orElseThrow(CleOrganisationRevoquee::new);
        CleDeDonnees d = cles.version(o, ObjetChiffre.version(contenu)).orElseThrow(CleOrganisationRevoquee::new);
        return ObjetChiffre.dechiffrer(deballer(d), cle, contenu);
    }

    private byte[] deballer(CleDeDonnees d) {
        Version v = new Version(d.organisation(), d.version());
        Instant maintenant = horloge.instant();
        Deballee gardee = deballees.get(v);
        if (gardee != null && maintenant.isBefore(gardee.expire())) {
            return gardee.cle();
        }
        deballees.remove(v);
        byte[] cle = coffres.coffre(d.coffre()).deballer(d.uriCle(), d.enveloppee());
        if (!duree.isZero()) {
            deballees.put(v, new Deballee(cle, maintenant.plus(duree)));
        }
        return cle;
    }

    /** Oublie les clés gardées d'une organisation : sa configuration vient de changer. */
    void oublier(IdentifiantOrganisation o) {
        deballees.keySet().removeIf(v -> v.organisation().equals(o));
    }
}
