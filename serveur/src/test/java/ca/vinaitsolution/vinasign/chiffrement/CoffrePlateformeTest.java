package ca.vinaitsolution.vinasign.chiffrement;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationRevoquee;
import ca.vinaitsolution.vinasign.chiffrement.infrastructure.ChiffrementConfiguration.ChiffrementProprietes;
import ca.vinaitsolution.vinasign.chiffrement.infrastructure.CoffrePlateforme;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** VS-133 — coffre de la plateforme : AES Key Wrap sous une clé nommée ; une clé retirée vaut révocation. */
class CoffrePlateformeTest {

    private static final String K1 = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String K2 = Base64.getEncoder().encodeToString(new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19,
            20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32});

    @Test
    void la_cle_enveloppee_se_deballe_sous_la_meme_cle_et_seulement_sous_elle() {
        CoffrePlateforme coffre = new CoffrePlateforme(Map.of("a", K1, "b", " " + K2 + " "));
        assertEquals("plateforme", coffre.code());
        byte[] dek = new byte[32];
        dek[3] = 7;
        byte[] enveloppee = coffre.envelopper("a", dek);
        assertArrayEquals(dek, coffre.deballer("a", enveloppee));
        assertThrows(CleOrganisationRevoquee.class, () -> coffre.deballer("b", enveloppee), "autre clé : déballage refusé");
        assertThrows(CleOrganisationRevoquee.class, () -> coffre.deballer("retiree", enveloppee));
        coffre.verifierUri("a");
        assertThrows(IllegalArgumentException.class, () -> coffre.verifierUri("inconnue"));
        assertThrows(IllegalStateException.class, () -> coffre.envelopper("a", new byte[5]), "clé de données invalide");
    }

    @Test
    void une_cle_de_plateforme_qui_n_est_pas_aes_256_est_refusee_au_demarrage() {
        assertThrows(IllegalStateException.class, () -> new CoffrePlateforme(Map.of("courte", Base64.getEncoder().encodeToString(new byte[16]))));
    }

    @Test
    void la_configuration_des_cles_de_plateforme_ne_montre_jamais_une_cle_dans_une_trace() {
        ChiffrementProprietes p = new ChiffrementProprietes(null, new ChiffrementProprietes.Plateforme(Map.of("principale", K2)), null);
        String trace = p.toString();
        assertTrue(trace.contains("principale"), "le nom de la clé reste lisible pour l'exploitation");
        assertFalse(trace.contains(K2), "jamais la clé elle-même");
        assertTrue(new ChiffrementProprietes.Plateforme(null).cles().isEmpty());
    }
}
