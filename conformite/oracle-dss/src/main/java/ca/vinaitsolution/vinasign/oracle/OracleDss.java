package ca.vinaitsolution.vinasign.oracle;

import eu.europa.esig.dss.enumerations.Indication;
import eu.europa.esig.dss.enumerations.SubIndication;
import eu.europa.esig.dss.model.FileDocument;
import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.simplereport.SimpleReport;
import eu.europa.esig.dss.spi.DSSUtils;
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier;
import eu.europa.esig.dss.spi.x509.CommonTrustedCertificateSource;
import eu.europa.esig.dss.validation.SignedDocumentValidator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Oracle de validation (VS-192) : valide chaque PDF du corpus avec EU DSS et la politique par défaut, en ne faisant
 * confiance qu'à l'ancre du corpus et <strong>sans réseau</strong> (aucune source CRL, OCSP ni AIA en ligne), comme la
 * vérification publique de VinaSign. Écrit {@code dss.json} : indication et sous-indication de la première signature
 * de chaque cas, au format des codes de VinaSign.
 *
 * <p>Usage : {@code OracleDss <dossier du corpus>}.
 */
public final class OracleDss {

    private OracleDss() {
    }

    public static void main(String[] arguments) throws IOException {
        Path corpus = Path.of(arguments[0]);
        CertificateToken ancre = DSSUtils.loadCertificate(Files.readAllBytes(corpus.resolve("ancre.pem")));
        List<String> lignes = new ArrayList<>();
        try (Stream<Path> fichiers = Files.list(corpus)) {
            for (Path pdf : fichiers.filter(f -> f.toString().endsWith(".pdf")).sorted().toList()) {
                lignes.add("  \"" + pdf.getFileName().toString().replace(".pdf", "") + "\": " + valider(pdf, ancre));
            }
        }
        Files.writeString(corpus.resolve("dss.json"), "{\n" + String.join(",\n", lignes) + "\n}\n");
        System.out.println(Files.readString(corpus.resolve("dss.json")));
    }

    private static String valider(Path pdf, CertificateToken ancre) {
        CommonTrustedCertificateSource confiance = new CommonTrustedCertificateSource();
        confiance.addCertificate(ancre);
        CommonCertificateVerifier verificateur = new CommonCertificateVerifier();
        verificateur.setTrustedCertSources(confiance);
        verificateur.setCrlSource(null);
        verificateur.setOcspSource(null);
        verificateur.setAIASource(null);
        SignedDocumentValidator validateur = SignedDocumentValidator.fromDocument(new FileDocument(pdf.toFile()));
        validateur.setCertificateVerifier(verificateur);
        SimpleReport rapport = validateur.validateDocument().getSimpleReport();
        String id = rapport.getFirstSignatureId();
        Indication indication = rapport.getIndication(id);
        SubIndication sous = rapport.getSubIndication(id);
        return "{\"indication\": \"" + code(indication.name()) + "\", \"sousIndication\": "
                + (sous == null ? "null" : "\"" + code(sous.name()) + "\"") + "}";
    }

    /** TOTAL_PASSED → total-passed : codes des référentiels de VinaSign. PASSED et FAILED (sans « TOTAL ») sont ramenés à leur équivalent. */
    static String code(String nom) {
        String n = nom.equals("PASSED") ? "TOTAL_PASSED" : nom.equals("FAILED") ? "TOTAL_FAILED" : nom;
        return n.toLowerCase().replace('_', '-');
    }
}
