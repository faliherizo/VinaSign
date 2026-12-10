package ca.vinaitsolution.vinasign.chiffrement;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.chiffrement.application.ChiffrerObjets;
import ca.vinaitsolution.vinasign.chiffrement.application.CoffresDeCles;
import ca.vinaitsolution.vinasign.chiffrement.application.ConfigurerCleOrganisation;
import ca.vinaitsolution.vinasign.chiffrement.application.port.ClesDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.application.port.CoffreDeCles;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationInaccessible;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationRevoquee;
import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.commun.domain.EvenementAudit;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** VS-133 — chiffrement par la clé active, clé déballée gardée un temps, configuration éprouvée puis rotation. */
class ChiffrementApplicationTest {

    private static final byte[] CLAIR = "%PDF-1.7".getBytes(StandardCharsets.UTF_8);
    private final IdentifiantOrganisation org = new IdentifiantOrganisation(UUID.randomUUID());
    private Optional<IdentifiantOrganisation> courante = Optional.of(org);
    private Instant maintenant = Instant.parse("2026-12-10T12:00:00Z");
    private final Clock horloge = new Clock() {
        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return maintenant;
        }
    };

    /** Coffre d'essai : « enveloppe » en ajoutant le nom de la clé ; révocable ; compte les déballages. */
    private static final class Coffre implements CoffreDeCles {
        final String code;
        final Set<String> revoquees = new HashSet<>();
        final AtomicInteger deballages = new AtomicInteger();
        boolean infidele;

        Coffre(String code) {
            this.code = code;
        }

        @Override
        public String code() {
            return code;
        }

        @Override
        public void verifierUri(String uriCle) {
            if (uriCle.startsWith("mauvaise")) {
                throw new IllegalArgumentException("mauvaise");
            }
        }

        @Override
        public byte[] envelopper(String uriCle, byte[] dek) {
            if (revoquees.contains(uriCle)) {
                throw new CleOrganisationRevoquee();
            }
            byte[] e = new byte[dek.length + 1];
            System.arraycopy(dek, 0, e, 0, dek.length);
            e[dek.length] = (byte) uriCle.hashCode();
            return e;
        }

        @Override
        public byte[] deballer(String uriCle, byte[] enveloppee) {
            deballages.incrementAndGet();
            if (revoquees.contains(uriCle) || enveloppee[enveloppee.length - 1] != (byte) uriCle.hashCode()) {
                throw new CleOrganisationRevoquee();
            }
            byte[] dek = java.util.Arrays.copyOf(enveloppee, enveloppee.length - 1);
            if (infidele) {
                dek[0] ^= 1;
            }
            return dek;
        }
    }

    private static final class Cles implements ClesDeDonnees {
        final Map<Integer, CleDeDonnees> parVersion = new TreeMap<>();

        @Override
        public Optional<CleDeDonnees> active(IdentifiantOrganisation o) {
            return parVersion.values().stream().reduce((a, b) -> b);
        }

        @Override
        public Optional<CleDeDonnees> version(IdentifiantOrganisation o, int version) {
            return Optional.ofNullable(parVersion.get(version));
        }

        @Override
        public List<CleDeDonnees> toutes(IdentifiantOrganisation o) {
            return List.copyOf(parVersion.values());
        }

        @Override
        public void ajouter(CleDeDonnees cle) {
            parVersion.put(cle.version(), cle);
        }

        @Override
        public void reenvelopper(CleDeDonnees cle) {
            parVersion.put(cle.version(), cle);
        }
    }

    private final Coffre coffre = new Coffre("azure-key-vault");
    private final Cles cles = new Cles();
    private final List<EvenementAudit> audit = new ArrayList<>();
    private final AtomicInteger graine = new AtomicInteger();

    private byte[] aleatoire(int n) {
        byte[] o = new byte[n];
        o[0] = (byte) graine.incrementAndGet();
        return o;
    }

    private ChiffrerObjets chiffrement(Duration duree) {
        return new ChiffrerObjets(new ChiffrerObjets.Sources(() -> courante, cles, new CoffresDeCles(List.of(coffre)), this::aleatoire), horloge, duree);
    }

    private ConfigurerCleOrganisation configuration(ChiffrerObjets chiffrement) {
        return new ConfigurerCleOrganisation(cles, new CoffresDeCles(List.of(coffre, new Coffre("plateforme"))), this::aleatoire, chiffrement,
                new ConfigurerCleOrganisation.Contexte(() -> courante, () -> new Acteur("admin"), audit::add, UUID::randomUUID, horloge));
    }

    @Test
    void sans_cle_l_objet_reste_en_clair_avec_une_cle_il_est_chiffre_et_relu() {
        ChiffrerObjets c = chiffrement(Duration.ofMinutes(5));
        assertSame(CLAIR, c.chiffrer("k", CLAIR));
        assertSame(CLAIR, c.dechiffrer("k", CLAIR));
        configuration(c).configurer("azure-key-vault", "cle-a");
        byte[] chiffre = c.chiffrer("k", CLAIR);
        assertNotEquals(new String(CLAIR, StandardCharsets.ISO_8859_1), new String(chiffre, StandardCharsets.ISO_8859_1));
        assertArrayEquals(CLAIR, c.dechiffrer("k", chiffre));
        courante = Optional.empty();
        assertSame(CLAIR, c.chiffrer("k", CLAIR), "hors organisation : rien à chiffrer");
        assertThrows(CleOrganisationRevoquee.class, () -> c.dechiffrer("k", chiffre), "hors organisation : rien à déchiffrer");
    }

    @Test
    void la_cle_deballee_est_gardee_le_temps_prevu_puis_le_coffre_est_reinterroge() {
        ChiffrerObjets c = chiffrement(Duration.ofMinutes(5));
        configuration(c).configurer("azure-key-vault", "cle-a");
        int avant = coffre.deballages.get();
        byte[] chiffre = c.chiffrer("k", CLAIR);
        c.dechiffrer("k", chiffre);
        assertEquals(avant + 1, coffre.deballages.get(), "un seul déballage pendant la durée");
        coffre.revoquees.add("cle-a");
        assertArrayEquals(CLAIR, c.dechiffrer("k", chiffre), "encore gardée");
        maintenant = maintenant.plus(Duration.ofMinutes(5));
        assertThrows(CleOrganisationRevoquee.class, () -> c.dechiffrer("k", chiffre), "durée écoulée : le coffre refuse");
        assertThrows(CleOrganisationRevoquee.class, () -> c.dechiffrer("k", new byte[] {'V', 'S', 'C', '1', 0, 0, 0, 9, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0}), "version inconnue");
    }

    @Test
    void la_rotation_reenveloppe_les_cles_precedentes_et_laisse_celles_que_le_coffre_refuse() {
        ChiffrerObjets c = chiffrement(Duration.ZERO);
        ConfigurerCleOrganisation config = configuration(c);
        assertTrue(config.consulter().isEmpty());
        config.configurer("azure-key-vault", "cle-a");
        byte[] ancien = c.chiffrer("k", CLAIR);
        config.configurer("azure-key-vault", "cle-b");
        assertEquals("cle-b", cles.version(org, 1).orElseThrow().uriCle(), "v1 ré-enveloppée par la nouvelle clé");
        coffre.revoquees.add("cle-a");
        assertArrayEquals(CLAIR, c.dechiffrer("k", ancien), "l'ancien objet ne dépend plus de la clé remplacée");
        coffre.revoquees.add("cle-b");
        assertEquals(3, config.configurer("plateforme", "cle-p").version());
        assertEquals("cle-b", cles.version(org, 1).orElseThrow().uriCle(), "son coffre refuse : laissée telle quelle");
        assertThrows(CleOrganisationRevoquee.class, () -> c.dechiffrer("k", ancien));
        assertEquals(3, config.consulter().orElseThrow().version());
        assertEquals(3, audit.size());
        assertEquals("cle-organisation-configuree", audit.get(2).action());
        assertEquals("plateforme:3", audit.get(2).cible());
    }

    @Test
    void une_cle_qui_ne_passe_pas_l_essai_n_est_pas_retenue() {
        ConfigurerCleOrganisation config = configuration(chiffrement(Duration.ZERO));
        coffre.revoquees.add("cle-revoquee");
        assertEquals("cle-organisation-inaccessible", assertThrows(CleOrganisationInaccessible.class,
                () -> config.configurer("azure-key-vault", "cle-revoquee")).type());
        assertThrows(CleOrganisationInaccessible.class, () -> config.configurer("azure-key-vault", "mauvaise-adresse"));
        assertThrows(CleOrganisationInaccessible.class, () -> config.configurer("inconnu", "cle"));
        coffre.infidele = true;
        assertThrows(CleOrganisationInaccessible.class, () -> config.configurer("azure-key-vault", "cle-a"));
        assertTrue(cles.parVersion.isEmpty());
        assertTrue(audit.isEmpty());
        courante = Optional.empty();
        assertThrows(IllegalArgumentException.class, config::consulter);
    }
}
