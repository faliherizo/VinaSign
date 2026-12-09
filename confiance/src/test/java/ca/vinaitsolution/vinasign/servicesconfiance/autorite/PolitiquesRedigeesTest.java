package ca.vinaitsolution.vinasign.servicesconfiance.autorite;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * VS-200 : les politiques publiées (CP, DPC, PH, DPH) sont versionnées, et leur code de publication est celui de leur
 * fichier, donc de l'adresse {@code /politiques/<code>.pdf}. Tant que l'avis juridique n'est pas rendu (VS-205), aucune
 * ne se dit « qualifiée » ni « reconnue ».
 */
class PolitiquesRedigeesTest {

    private static final Path DOSSIER = Path.of("../docs/conformite/politiques");
    private static final Pattern VERSION = Pattern.compile("^\\| *Version *\\| *(\\d+\\.\\d+) *\\|", Pattern.MULTILINE);
    private static final Pattern INTERDIT = Pattern.compile("(?iu)\\b(qualifiée?s?|reconnue?s?)\\b");

    private static List<Path> politiques() throws Exception {
        try (var fichiers = Files.list(DOSSIER)) {
            return fichiers.filter(f -> f.toString().endsWith(".md") && !f.getFileName().toString().equals("README.md")).sorted().toList();
        }
    }

    @Test
    void les_quatre_politiques_sont_presentes() throws Exception {
        assertThat(politiques()).extracting(f -> f.getFileName().toString())
                .contains("pc-icp-vina.md", "dpc-icp-vina.md", "ph-vinasign-time.md", "dph-vinasign-time.md");
    }

    @Test
    void chaque_politique_porte_son_code_sa_version_et_son_historique() throws Exception {
        for (Path p : politiques()) {
            String texte = Files.readString(p);
            String code = p.getFileName().toString().replace(".md", "");
            assertThat(texte).as(code).contains("| Code de publication | `" + code + "` |").contains("## Historique des versions");
            var version = VERSION.matcher(texte);
            assertThat(version.find()).as(code + " : version").isTrue();
            assertThat(texte).as(code + " : version dans l'historique").containsPattern("(?m)^\\| " + Pattern.quote(version.group(1)) + " \\|");
        }
    }

    @Test
    void aucune_politique_ne_se_dit_qualifiee_ni_reconnue() throws Exception {
        for (Path p : politiques()) {
            assertThat(INTERDIT.matcher(Files.readString(p)).results().map(r -> r.group()).toList()).as(p.getFileName().toString()).isEmpty();
        }
    }
}
