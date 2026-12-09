package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.confiance.application.SignerAvecCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.application.port.EmissionCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.application.port.ModuleCertificatsIndividuels;
import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** VS-173 — une clé éphémère par signature : générée, certifiée, utilisée, puis toujours détruite. */
class SignerAvecCertificatIndividuelTest {

    private static final AttestationIdentite ATTESTATION = new AttestationIdentite("fournisseur-essai", "document", "eleve", "verif-1",
            Instant.parse("2026-12-06T12:00:00Z"));
    private static final byte[] CERTIFICAT = {4, 2};

    /** Module en mémoire : trace chaque appel dans l'ordre. */
    private static final class Module implements ModuleCertificatsIndividuels {
        final List<String> appels = new ArrayList<>();
        RuntimeException panneInstallation;

        @Override
        public byte[] demander(String etiquette, String sujet) {
            appels.add("demander " + etiquette + " " + sujet);
            return new byte[] {1, 0};
        }

        @Override
        public void installer(String etiquette, byte[] certificat) {
            appels.add("installer " + etiquette + " " + certificat.length);
            if (panneInstallation != null) {
                throw panneInstallation;
            }
        }

        @Override
        public byte[] signer(String etiquette, byte[] donnees) {
            appels.add("signer " + etiquette);
            return new byte[] {(byte) donnees.length};
        }

        @Override
        public void detruire(String etiquette) {
            appels.add("detruire " + etiquette);
        }
    }

    private final Module module = new Module();
    private final List<byte[]> demandesRecues = new ArrayList<>();
    private final EmissionCertificatIndividuel emission = (sujet, csr, attestation) -> {
        assertSame(ATTESTATION, attestation);
        assertEquals("CN=Personne", sujet);
        demandesRecues.add(csr);
        return CERTIFICAT.clone();
    };
    private final UUID id = UUID.randomUUID();

    private SignerAvecCertificatIndividuel cas(EmissionCertificatIndividuel e) {
        return new SignerAvecCertificatIndividuel(module, e, () -> id);
    }

    @Test
    void la_cle_est_certifiee_signe_dans_le_module_puis_est_detruite() {
        String etiquette = "individuel-" + id;
        byte[] signature = cas(emission).executer("CN=Personne", ATTESTATION, s -> {
            assertArrayEquals(CERTIFICAT, s.certificat());
            s.certificat()[0] = 9;
            assertArrayEquals(CERTIFICAT, s.certificat(), "le certificat rendu est une copie");
            return s.signer(new byte[3]);
        });
        assertArrayEquals(new byte[] {3}, signature);
        assertArrayEquals(new byte[] {1, 0}, demandesRecues.get(0), "la demande PKCS#10 du module est transmise");
        assertEquals(List.of("demander " + etiquette + " CN=Personne", "installer " + etiquette + " 2", "signer " + etiquette,
                "detruire " + etiquette), module.appels);
    }

    @Test
    void la_cle_est_detruite_si_l_emission_echoue() {
        IllegalStateException refus = new IllegalStateException("422");
        assertSame(refus, assertThrows(IllegalStateException.class, () -> cas((s, c, a) -> {
            throw refus;
        }).executer("CN=Personne", ATTESTATION, s -> fail("aucun usage sans certificat"))));
        assertEquals("detruire individuel-" + id, module.appels.get(module.appels.size() - 1));
        assertEquals(2, module.appels.size());
    }

    @Test
    void la_cle_est_detruite_si_l_installation_ou_l_usage_echoue() {
        module.panneInstallation = new IllegalStateException("autre clé");
        assertThrows(IllegalStateException.class, () -> cas(emission).executer("CN=Personne", ATTESTATION, s -> fail("pas d'usage")));
        assertEquals("detruire individuel-" + id, module.appels.get(module.appels.size() - 1));

        module.panneInstallation = null;
        module.appels.clear();
        AtomicReference<SignerAvecCertificatIndividuel.Signataire> retenu = new AtomicReference<>();
        RuntimeException echec = new RuntimeException("usage");
        assertSame(echec, assertThrows(RuntimeException.class, () -> cas(emission).executer("CN=Personne", ATTESTATION, s -> {
            retenu.set(s);
            throw echec;
        })));
        assertEquals("detruire individuel-" + id, module.appels.get(module.appels.size() - 1));
        assertNotNull(retenu.get());
    }

    @Test
    void l_attestation_exige_chacun_de_ses_champs() {
        Instant t = Instant.now();
        assertThrows(NullPointerException.class, () -> new AttestationIdentite(null, "m", "a", "r", t));
        assertThrows(NullPointerException.class, () -> new AttestationIdentite("f", null, "a", "r", t));
        assertThrows(NullPointerException.class, () -> new AttestationIdentite("f", "m", null, "r", t));
        assertThrows(NullPointerException.class, () -> new AttestationIdentite("f", "m", "a", null, t));
        assertThrows(NullPointerException.class, () -> new AttestationIdentite("f", "m", "a", "r", null));
    }
}
