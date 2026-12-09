package ca.vinaitsolution.vinasign.servicesconfiance;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * pkilint (lint_pkix_cert et lint_crl, RFC 5280) sur un certificat ou une CRL : renvoie les constatations de gravité ERROR ou FATAL, vide si
 * aucune. L'exécutable vient de la variable PKILINT, sinon de l'environnement Python du poste
 * (~/.venvs/vinasign-outils), sinon du PATH (CI : pip install pkilint). Absent, l'essai échoue : jamais ignoré.
 */
public final class Pkilint {

    private Pkilint() {
    }

    public static String erreurs(X509Certificate certificat) throws Exception {
        return lancer(certificat.getEncoded(), "lint_pkix_cert");
    }

    /** lint_crl, profil PKIX (RFC 5280 § 5). */
    public static String erreursCrl(byte[] der) throws Exception {
        return lancer(der, "lint_crl", "-t", "CRL", "-p", "PKIX");
    }

    private static String lancer(byte[] der, String outil, String... options) throws Exception {
        Path fichier = Files.createTempFile("document", ".der");
        Path diagnostics = Files.createTempFile("pkilint", ".err");
        try {
            Files.write(fichier, der);
            List<String> commande = new ArrayList<>(List.of(executable(outil), "lint"));
            commande.addAll(List.of(options));
            commande.addAll(List.of("-s", "ERROR", "--document-format", "DER", fichier.toString()));
            // Les avertissements de Python (dépréciations) vont sur l'erreur standard : seuls la sortie et le code comptent.
            Process lint = new ProcessBuilder(commande).redirectError(diagnostics.toFile()).start();
            String sortie = new String(lint.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (!lint.waitFor(60, TimeUnit.SECONDS)) {
                lint.destroyForcibly();
                throw new IllegalStateException("pkilint n'a pas répondu en 60 s.");
            }
            if (lint.exitValue() != 0 && sortie.isEmpty()) {
                return "pkilint, code " + lint.exitValue() + " : " + Files.readString(diagnostics).strip();
            }
            return sortie;
        } finally {
            Files.deleteIfExists(fichier);
            Files.deleteIfExists(diagnostics);
        }
    }

    /** PKILINT désigne lint_pkix_cert ; les autres outils de pkilint sont installés à côté. */
    private static String executable(String outil) {
        String impose = System.getenv("PKILINT");
        if (impose != null && !impose.isBlank()) {
            Path chemin = Path.of(impose);
            return chemin.getParent() == null ? outil : chemin.resolveSibling(outil).toString();
        }
        Path poste = Path.of(System.getProperty("user.home"), ".venvs", "vinasign-outils", "bin", outil);
        return Files.isExecutable(poste) ? poste.toString() : outil;
    }
}
