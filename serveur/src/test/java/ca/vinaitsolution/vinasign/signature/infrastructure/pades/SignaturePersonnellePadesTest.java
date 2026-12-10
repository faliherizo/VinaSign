package ca.vinaitsolution.vinasign.signature.infrastructure.pades;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.application.port.CertificatsIndividuels;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteSignataire;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import ca.vinaitsolution.vinasign.commun.domain.SignaturePersonnelleRefusee;
import ca.vinaitsolution.vinasign.enveloppe.infrastructure.Pdfs;
import java.security.KeyPair;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.cms.ContentInfo;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.junit.jupiter.api.Test;

/** VS-130 — signature PAdES personnelle : identité fraîche exigée, révision incrémentale, CMS vérifiable. */
class SignaturePersonnellePadesTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
    private static final IdentiteSignataire SIGNATAIRE = new IdentiteSignataire(new IdentifiantOrganisation(UUID.randomUUID()), UUID.randomUUID(),
            UUID.randomUUID(), UUID.randomUUID());
    private static final IdentiteVerifiee IDENTITE = new IdentiteVerifiee("fournisseur", "piece-identite", "substantiel", "ref-1",
            HORLOGE.instant());

    /** Clé EC en mémoire, certifiée par l'autorité d'essai : trace le sujet et l'identité reçus. */
    private static final class Certificats implements CertificatsIndividuels {
        final KeyPair paire = ca.vinaitsolution.vinasign.signature.cle.Certificats.paire("EC");
        final List<String> sujets = new ArrayList<>();
        IdentiteVerifiee recue;

        @Override
        public <T> T avec(String sujet, IdentiteVerifiee identite, Function<CleIndividuelle, T> usage) {
            sujets.add(sujet);
            recue = identite;
            return usage.apply(new CleIndividuelle() {
                @Override
                public byte[] certificat() {
                    try {
                        return ca.vinaitsolution.vinasign.signature.cle.Certificats.pour(paire.getPublic()).getEncoded();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }

                @Override
                public byte[] signer(byte[] donnees) {
                    try {
                        Signature s = Signature.getInstance("SHA256withECDSA");
                        s.initSign(paire.getPrivate());
                        s.update(donnees);
                        return s.sign();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }
            });
        }
    }

    private final Certificats certificats = new Certificats();

    @Test
    void la_revision_signee_garde_les_octets_d_origine_et_sa_signature_se_verifie() throws Exception {
        byte[] pdf = Pdfs.pages(1);
        byte[] signe = new SignaturePersonnellePades(s -> Optional.of(IDENTITE), certificats, "", HORLOGE).signer(SIGNATAIRE, "Tremblay, Anne", pdf);

        assertArrayEquals(pdf, Arrays.copyOf(signe, pdf.length), "révision incrémentale : le PDF reçu reste en tête");
        assertEquals(List.of("CN=Tremblay\\, Anne"), certificats.sujets);
        assertSame(IDENTITE, certificats.recue);
        try (PDDocument doc = PDDocument.load(signe)) {
            PDSignature s = doc.getSignatureDictionaries().get(0);
            assertEquals("Tremblay, Anne", s.getName());
            assertEquals(PDSignature.SUBFILTER_ETSI_CADES_DETACHED.getName(), s.getSubFilter());
            CMSSignedData cms;
            try (ASN1InputStream asn1 = new ASN1InputStream(s.getContents(signe))) {
                cms = new CMSSignedData(new CMSProcessableByteArray(s.getSignedContent(signe)), ContentInfo.getInstance(asn1.readObject()));
            }
            SignerInformation si = cms.getSignerInfos().getSigners().iterator().next();
            X509CertificateHolder titulaire = (X509CertificateHolder) cms.getCertificates().getMatches(si.getSID()).iterator().next();
            assertTrue(si.verify(new JcaSimpleSignerInfoVerifierBuilder().build(titulaire)));
            assertNotNull(si.getSignedAttributes().get(PKCSObjectIdentifiers.id_aa_signingCertificateV2));
            assertNull(si.getSignedAttributes().get(PKCSObjectIdentifiers.pkcs_9_at_signingTime), "PAdES : l'heure est dans le dictionnaire");
        }
    }

    @Test
    void sans_verification_fraiche_aucun_certificat_n_est_demande() {
        SignaturePersonnelleRefusee refus = assertThrows(SignaturePersonnelleRefusee.class,
                () -> new SignaturePersonnellePades(s -> Optional.empty(), certificats, "", HORLOGE).signer(SIGNATAIRE, "Anne", Pdfs.pages(1)));
        assertEquals("verification-identite-perimee", refus.type());
        assertTrue(certificats.sujets.isEmpty());
    }
}
