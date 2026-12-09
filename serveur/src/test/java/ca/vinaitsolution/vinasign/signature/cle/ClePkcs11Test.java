package ca.vinaitsolution.vinasign.signature.cle;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.signature.domain.AlgorithmeSignature;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs11;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Refus de l'adaptateur PKCS#11 (VS-152) : chacun empêche le démarrage avec une clé de cachet inacceptable. */
class ClePkcs11Test {

    @Test
    void une_cle_generee_extractible_est_refusee() throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm("EC", true);
        var refus = assertThrows(IllegalStateException.class,
                () -> new ClePkcs11(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), jeton.etiquette, List.of(jeton.certificat)));
        assertTrue(refus.getMessage().contains("extractible"));
    }

    @Test
    void une_cle_non_extractible_mais_non_sensible_est_refusee() throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm("EC", false, false);
        var refus = assertThrows(IllegalStateException.class,
                () -> new ClePkcs11(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), jeton.etiquette, List.of(jeton.certificat)));
        assertTrue(refus.getMessage().contains("non sensible"));
    }

    @Test
    void une_cle_sensible_mais_extractible_est_refusee() throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm("EC", true, true);
        var refus = assertThrows(IllegalStateException.class,
                () -> new ClePkcs11(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), jeton.etiquette, List.of(jeton.certificat)));
        assertTrue(refus.getMessage().contains("extractible"));
    }

    @Test
    void une_etiquette_absente_du_module_est_refusee() throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm("EC", false);
        var refus = assertThrows(IllegalStateException.class,
                () -> new ClePkcs11(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), "inconnue", List.of(jeton.certificat)));
        assertTrue(refus.getMessage().contains("inconnue"));
    }

    @Test
    void un_certificat_qui_ne_porte_pas_la_cle_du_module_est_refuse() throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm("EC", false);
        var autre = Certificats.pour(Certificats.paire("EC").getPublic());
        var refus = assertThrows(IllegalStateException.class,
                () -> new ClePkcs11(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), jeton.etiquette, List.of(autre)));
        assertTrue(refus.getMessage().contains("ne correspond pas"));
    }

    @Test
    void un_module_introuvable_est_refuse() throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm("EC", false);
        var refus = assertThrows(IllegalStateException.class,
                () -> new ClePkcs11(Path.of("absent.cfg"), JetonSoftHsm.PIN.toCharArray(), jeton.etiquette, List.of(jeton.certificat)));
        assertTrue(refus.getMessage().contains("inaccessible"));
    }

    @Test
    void une_chaine_absente_est_refusee_avant_tout_acces_au_module() {
        assertThrows(IllegalStateException.class, () -> new ClePkcs11(Path.of("absent.cfg"), new char[0], "cachet", List.of()));
        assertThrows(IllegalStateException.class, () -> new ClePkcs11(Path.of("absent.cfg"), new char[0], "cachet", null));
    }

    @Test
    void le_pin_est_efface_apres_usage_et_la_trace_ne_nomme_que_le_titulaire() throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm("RSA", false);
        char[] pin = JetonSoftHsm.PIN.toCharArray();
        var cle = new ClePkcs11(jeton.configuration, pin, jeton.etiquette, List.of(jeton.certificat));
        assertArrayEquals(new char[pin.length], pin);
        assertEquals(AlgorithmeSignature.RSA_SHA256, cle.algorithme());
        assertEquals("ClePkcs11[CN=Cachet d'essai]", cle.toString());
    }
}
