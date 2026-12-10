package ca.vinaitsolution.vinasign.confiance.infrastructure;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import ca.vinaitsolution.vinasign.commun.domain.SignaturePersonnelleRefusee;
import ca.vinaitsolution.vinasign.confiance.application.SignerAvecCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.application.port.ModuleCertificatsIndividuels;
import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.http.HttpStatus;

/** VS-130 — l'identité vérifiée devient l'attestation de l'AC ; un refus de l'AC devient un refus que le signataire peut lever. */
class CertificatsIndividuelsParAcTest {

    private static final IdentiteVerifiee IDENTITE = new IdentiteVerifiee("fournisseur", "piece-identite", "substantiel", "ref-1",
            Instant.parse("2026-12-10T12:00:00Z"));

    private final List<String> detruites = new ArrayList<>();
    private final ModuleCertificatsIndividuels module = new ModuleCertificatsIndividuels() {
        @Override
        public byte[] demander(String etiquette, String sujet) {
            return new byte[] {1};
        }

        @Override
        public void installer(String etiquette, byte[] certificat) {
            // Le module d'essai n'a rien à associer.
        }

        @Override
        public byte[] signer(String etiquette, byte[] donnees) {
            return new byte[] {(byte) donnees.length};
        }

        @Override
        public void detruire(String etiquette) {
            detruites.add(etiquette);
        }
    };

    @Test
    void l_attestation_reprend_l_identite_et_la_cle_signe_pour_l_usage() {
        List<AttestationIdentite> recues = new ArrayList<>();
        var ac = new CertificatsIndividuelsParAc(new SignerAvecCertificatIndividuel(module, (sujet, csr, a) -> {
            recues.add(a);
            return new byte[] {7, 7};
        }, UUID::randomUUID));
        byte[] signature = ac.avec("CN=Anne", IDENTITE, cle -> {
            assertArrayEquals(new byte[] {7, 7}, cle.certificat());
            return cle.signer(new byte[3]);
        });
        assertArrayEquals(new byte[] {3}, signature);
        assertEquals(new AttestationIdentite("fournisseur", "piece-identite", "substantiel", "ref-1", IDENTITE.verifieeLe()), recues.get(0));
        assertEquals(1, detruites.size());
    }

    @Test
    void un_refus_de_l_ac_ou_l_absence_de_services_de_confiance_rend_la_signature_indisponible() {
        var ac = new CertificatsIndividuelsParAc(new SignerAvecCertificatIndividuel(module, (sujet, csr, a) -> {
            throw new HttpClientErrorException(HttpStatus.UNPROCESSABLE_CONTENT);
        }, UUID::randomUUID));
        assertEquals("signature-personnelle-indisponible",
                assertThrows(SignaturePersonnelleRefusee.class, () -> ac.avec("CN=Anne", IDENTITE, cle -> 1)).type());
        assertEquals(1, detruites.size(), "la clé est détruite malgré le refus");
        assertEquals("signature-personnelle-indisponible",
                assertThrows(SignaturePersonnelleRefusee.class, () -> new CertificatsIndividuelsAbsents().avec("CN=Anne", IDENTITE, cle -> 1)).type());
    }
}
