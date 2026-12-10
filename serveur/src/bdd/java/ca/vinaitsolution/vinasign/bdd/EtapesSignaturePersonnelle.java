package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import io.cucumber.java.After;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.text.PDFTextStripper;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Signature PAdES personnelle (VS-130) : la chaîne réelle, du niveau exigé au document final. Le certificat est émis par
 * le connecteur d'essai de l'AC et la clé éphémère vit dans SoftHSM2 (comme pour VS-173).
 */
public class EtapesSignaturePersonnelle {

    @Autowired
    Api api;

    @Autowired
    EtapesEnveloppe enveloppes;

    @Autowired
    EtapesEnveloppeDocument documents;

    @Autowired
    EtapesEnveloppeSignataire signataires;

    @Autowired
    EtapesSessionVerificationIdentite verification;

    @After("@VS-130")
    public void retablir() {
        EtapesCachetOrganisation.Autorite.CONNECTEUR.refusIndividuel = 0;
    }

    /** Signataire du document : signature CMS vérifiée sur la plage d'octets qu'elle couvre, et son certificat. */
    record Signature(X509Certificate certificat, boolean valide) {
    }

    static List<Signature> signatures(byte[] pdf) throws Exception {
        List<Signature> resultat = new ArrayList<>();
        try (PDDocument doc = PDDocument.load(pdf)) {
            for (PDSignature s : doc.getSignatureDictionaries()) {
                if (s.getCOSObject().getNameAsString("Type", "").equals("DocTimeStamp")) {
                    continue;
                }
                // /Contents est complété de zéros jusqu'à la taille réservée : seul le premier objet ASN.1 est la signature.
                CMSSignedData cms;
                try (org.bouncycastle.asn1.ASN1InputStream asn1 = new org.bouncycastle.asn1.ASN1InputStream(s.getContents(pdf))) {
                    cms = new CMSSignedData(new CMSProcessableByteArray(s.getSignedContent(pdf)),
                            org.bouncycastle.asn1.cms.ContentInfo.getInstance(asn1.readObject()));
                }
                SignerInformation si = cms.getSignerInfos().getSigners().iterator().next();
                X509CertificateHolder titulaire = (X509CertificateHolder) cms.getCertificates().getMatches(si.getSID()).iterator().next();
                X509Certificate x509 = (X509Certificate) CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(titulaire.getEncoded()));
                resultat.add(new Signature(x509, si.verify(new JcaSimpleSignerInfoVerifierBuilder().build(titulaire))));
            }
        }
        return resultat;
    }

    @Etantdonné("{string} a envoyé une enveloppe à signer par {string} avec un certificat personnel, puis par {string}")
    public void envoyee(String acteur, String personnel, String second) throws Exception {
        enveloppes.enveloppeCreee(acteur, "document");
        String niveau = enveloppes.code("niveau-authentification", v -> "true".equals(v.path("attributs").path("certificatPersonnel").asString()));
        enveloppes.designesAvecNiveaux(acteur, List.of(personnel, second), Arrays.asList(niveau, null));
        documents.depotConfirme(acteur, 2);
        documents.places(acteur, List.of(
                Map.of("signataire", personnel, "type", "signature", "libelle", "Signature de " + personnel, "page", "1"),
                Map.of("signataire", second, "type", "signature", "libelle", "Signature de " + second, "page", "2")));
        enveloppes.envoyee(acteur);
    }

    @Etantdonné("{string} a ouvert son invitation et consenti")
    public void ouverte(String nom) throws Exception {
        signataires.ouvrirInvitation(nom);
        signataires.consentir(nom);
    }

    @Quand("{string} fait vérifier son identité")
    public void verifier(String nom) throws Exception {
        verification.reussiePourJeton(signataires.jeton(nom));
    }

    @Etantdonné("{string} a fait vérifier son identité il y a {int} minutes")
    public void verifieeIlYA(String nom, int minutes) throws Exception {
        verifier(nom);
        enveloppes.base().update("""
                UPDATE verification_identite SET fin = now() - make_interval(mins => ?)
                WHERE session_id = (SELECT session_id FROM verification_identite v JOIN signataire s ON s.id = v.signataire_id
                                    WHERE s.enveloppe_id = ?::uuid AND s.nom = ? LIMIT 1)""", minutes, enveloppes.enveloppe(), nom);
    }

    @Alors("le journal de l'enveloppe consigne la signature personnelle de {string}")
    public void consignee(String nom) {
        Integer n = enveloppes.base().queryForObject("""
                SELECT count(*) FROM evenement_enveloppe e JOIN signataire s ON s.id::text = e.donnees ->> 'signataire'
                WHERE e.enveloppe_id = ?::uuid AND e.type = 'signature-personnelle-apposee' AND s.nom = ?""", Integer.class, enveloppes.enveloppe(), nom);
        assertThat(n).isEqualTo(1);
    }

    @Quand("{string} ouvre son invitation, consent et lit le document à signer")
    public void lire(String nom) throws Exception {
        ouverte(nom);
        signataires.lire(nom);
    }

    @Alors("le document lu porte la signature personnelle valide de {string}")
    public void luSigne(String nom) throws Exception {
        List<Signature> s = signatures(signataires.lu());
        assertThat(s).hasSize(1);
        assertThat(s.get(0).valide()).isTrue();
        assertThat(s.get(0).certificat().getSubjectX500Principal().getName()).isEqualTo("CN=" + nom);
    }

    private byte[] documentFinal() throws Exception {
        MockHttpServletResponse r = enveloppes.appel(enveloppes.createur(), get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/documents/"
                + enveloppes.codeExistant("nature-document", "final")), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return r.getContentAsByteArray();
    }

    @Alors("le document final porte la signature personnelle de {string} puis le sceau, toutes deux valides")
    public void finalSigne(String nom) throws Exception {
        List<Signature> s = signatures(documentFinal());
        assertThat(s).hasSize(2).allMatch(Signature::valide);
        assertThat(s.get(0).certificat().getSubjectX500Principal().getName()).isEqualTo("CN=" + nom);
        assertThat(s.get(1).certificat().getSubjectX500Principal().getName()).isNotEqualTo("CN=" + nom);
    }

    @Alors("le document final porte les noms tapés par {string} et par {string}")
    public void nomsTapes(String premier, String second) throws Exception {
        try (PDDocument doc = PDDocument.load(documentFinal())) {
            assertThat(new PDFTextStripper().getText(doc)).contains(signataires.nomsTapes.get(premier)).contains(signataires.nomsTapes.get(second));
        }
    }

    @Alors("le refus nomme le problème {string}")
    public void probleme(String type) throws Exception {
        assertThat(api.corps().path("type").asString()).endsWith("/" + type);
    }

    @Alors("aucune révision du document n'existe")
    public void aucuneRevision() {
        assertThat(enveloppes.base().queryForObject("SELECT count(*) FROM version_document WHERE enveloppe_id = ?::uuid AND nature = 'revision'",
                Integer.class, enveloppes.enveloppe())).isZero();
    }

    @Alors("{string} n'a pas encore signé")
    public void pasSigne(String nom) {
        assertThat(enveloppes.base().queryForObject("SELECT agi_le FROM signataire WHERE enveloppe_id = ?::uuid AND nom = ?", java.sql.Timestamp.class,
                enveloppes.enveloppe(), nom)).isNull();
    }
}
