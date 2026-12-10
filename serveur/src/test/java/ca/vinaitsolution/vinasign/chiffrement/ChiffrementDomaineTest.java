package ca.vinaitsolution.vinasign.chiffrement;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.chiffrement.domain.CleDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.application.ObjetChiffre;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-133 — format des objets chiffrés et clé de données enveloppée. */
class ChiffrementDomaineTest {

    private static final byte[] DEK = new byte[32];
    private static final byte[] NONCE = new byte[12];
    private static final byte[] CLAIR = "%PDF-1.7 contenu".getBytes(StandardCharsets.UTF_8);

    @Test
    void un_objet_chiffre_porte_sa_version_et_ne_se_dechiffre_que_sous_sa_cle_d_objet() {
        byte[] chiffre = ObjetChiffre.chiffrer(DEK, 7, NONCE, "enveloppes/a.pdf", CLAIR);
        assertTrue(ObjetChiffre.estChiffre(chiffre));
        assertFalse(ObjetChiffre.estChiffre(CLAIR));
        assertFalse(ObjetChiffre.estChiffre(new byte[] {'V', 'S', 'C', '1'}), "trop court pour un en-tête");
        assertEquals(7, ObjetChiffre.version(chiffre));
        assertArrayEquals(CLAIR, ObjetChiffre.dechiffrer(DEK, "enveloppes/a.pdf", chiffre));
        assertThrows(ObjetChiffre.ObjetAltere.class, () -> ObjetChiffre.dechiffrer(DEK, "enveloppes/b.pdf", chiffre), "objet déplacé");
        chiffre[chiffre.length - 1] ^= 1;
        assertThrows(ObjetChiffre.ObjetAltere.class, () -> ObjetChiffre.dechiffrer(DEK, "enveloppes/a.pdf", chiffre), "objet altéré");
        assertThrows(IllegalArgumentException.class, () -> ObjetChiffre.chiffrer(DEK, 1, new byte[8], "c", CLAIR));
        assertThrows(IllegalStateException.class, () -> ObjetChiffre.chiffrer(new byte[5], 1, NONCE, "c", CLAIR), "clé AES invalide");
    }

    @Test
    void la_cle_de_donnees_est_complete_immuable_identifiee_par_organisation_et_version_et_jamais_tracee() {
        IdentifiantOrganisation o = new IdentifiantOrganisation(UUID.randomUUID());
        byte[] enveloppe = {1, 2, 3};
        CleDeDonnees c = new CleDeDonnees(o, 1, "plateforme", "k", enveloppe, Instant.EPOCH);
        enveloppe[0] = 9;
        assertEquals(1, c.enveloppee()[0]);
        c.enveloppee()[1] = 9;
        assertEquals(2, c.enveloppee()[1]);
        CleDeDonnees autre = c.reenvelopper("azure-key-vault", "u", new byte[] {4});
        assertEquals(c, autre);
        assertEquals(c.hashCode(), autre.hashCode());
        assertEquals("azure-key-vault", autre.coffre());
        assertNotEquals(c, new CleDeDonnees(o, 2, "plateforme", "k", enveloppe, Instant.EPOCH));
        assertNotEquals(c, new CleDeDonnees(new IdentifiantOrganisation(UUID.randomUUID()), 1, "plateforme", "k", enveloppe, Instant.EPOCH));
        assertNotEquals(c, "autre");
        assertFalse(c.toString().contains("[1, 2, 3]"));
        assertTrue(c.toString().contains("version=1"));
        for (Runnable incomplete : new Runnable[] {
                () -> new CleDeDonnees(null, 1, "p", "k", enveloppe, Instant.EPOCH),
                () -> new CleDeDonnees(o, 0, "p", "k", enveloppe, Instant.EPOCH),
                () -> new CleDeDonnees(o, 1, null, "k", enveloppe, Instant.EPOCH),
                () -> new CleDeDonnees(o, 1, " ", "k", enveloppe, Instant.EPOCH),
                () -> new CleDeDonnees(o, 1, "p", null, enveloppe, Instant.EPOCH),
                () -> new CleDeDonnees(o, 1, "p", " ", enveloppe, Instant.EPOCH),
                () -> new CleDeDonnees(o, 1, "p", "k", null, Instant.EPOCH),
                () -> new CleDeDonnees(o, 1, "p", "k", new byte[0], Instant.EPOCH),
                () -> new CleDeDonnees(o, 1, "p", "k", enveloppe, null)}) {
            assertThrows(IllegalArgumentException.class, incomplete::run);
        }
    }
}
