package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-171 — lecture des réponses de l'autorité d'enregistrement et forme de l'opérateur transmis. */
class AutoriteEnregistrementHttpTest {

    @Test
    void une_reference_conforme_passe_telle_quelle_une_autre_par_son_empreinte() {
        assertEquals("admin-1.exploitation", AutoriteEnregistrementHttp.operateur("admin-1.exploitation"));
        assertEquals("9", AutoriteEnregistrementHttp.operateur("9"));
        assertEquals("a".repeat(80), AutoriteEnregistrementHttp.operateur("a".repeat(80)));
        assertEquals("acteur-" + Condensats.sha256Hex("a".repeat(81)).substring(0, 40), AutoriteEnregistrementHttp.operateur("a".repeat(81)));
        assertEquals("acteur-" + Condensats.sha256Hex("Admin").substring(0, 40), AutoriteEnregistrementHttp.operateur("Admin"));
        assertEquals("acteur-" + Condensats.sha256Hex("-a").substring(0, 40), AutoriteEnregistrementHttp.operateur("-a"));
        assertEquals(AutoriteEnregistrementHttp.operateur("a@b.c"), AutoriteEnregistrementHttp.operateur("a@b.c"), "toujours la même pour un même acteur");
    }

    @Test
    void une_reponse_incomplete_est_refusee() {
        String message = "Réponse de l'autorité d'enregistrement incomplète.";
        assertEquals(message, assertThrows(IllegalStateException.class, () -> AutoriteEnregistrementHttp.lue(null)).getMessage());
        assertThrows(IllegalStateException.class, () -> AutoriteEnregistrementHttp.lue(new AutoriteEnregistrementHttp.Vue(null, "en-attente", null, null)));
        assertThrows(IllegalStateException.class, () -> AutoriteEnregistrementHttp.lue(new AutoriteEnregistrementHttp.Vue(UUID.randomUUID(), null, null, null)));
        var complete = new AutoriteEnregistrementHttp.Vue(UUID.randomUUID(), "en-attente", null, null);
        assertSame(complete, AutoriteEnregistrementHttp.lue(complete));
    }

    @Test
    void le_certificat_delivre_donne_numero_et_echeance() throws Exception {
        X509Certificate x = Certificats.pour(Certificats.paire("EC").getPublic());
        CertificatCachet c = AutoriteEnregistrementHttp.certificat(new AutoriteEnregistrementHttp.Delivrance("ignore",
                Base64.getEncoder().encodeToString(x.getEncoded())));
        assertEquals(x.getSerialNumber().toString(16), c.numero());
        assertEquals(x.getNotAfter().toInstant(), c.expireLe());
        assertArrayEquals(x.getEncoded(), c.der());
        assertEquals("Demande approuvée sans certificat délivré.",
                assertThrows(IllegalStateException.class, () -> AutoriteEnregistrementHttp.certificat(null)).getMessage());
        assertThrows(IllegalStateException.class, () -> AutoriteEnregistrementHttp.certificat(new AutoriteEnregistrementHttp.Delivrance("1", null)));
        assertEquals("Certificat délivré illisible.", assertThrows(IllegalStateException.class, () -> AutoriteEnregistrementHttp.certificat(
                new AutoriteEnregistrementHttp.Delivrance("1", Base64.getEncoder().encodeToString(new byte[] {1, 2, 3})))).getMessage());
    }
}
