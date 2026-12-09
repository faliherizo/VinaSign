package ca.vinaitsolution.vinasign;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * VS-205 : tant que l'avis juridique n'a pas tranché, VinaSign ne se dit ni « qualifié », ni « reconnu », ni
 * « certifié », en français comme en anglais, sur tout ce qu'un client, un signataire ou un intégrateur lit : contrat OpenAPI, traductions des
 * interfaces, valeurs des référentiels. Ces termes ont un sens réglementaire (signature qualifiée, prestataire reconnu)
 * que la plateforme ne peut pas revendiquer avant l'audit et la décision de l'éditeur (jalons T3 et T4).
 *
 * <p>Le motif ne s'arrête pas aux mots isolés : un nom de champ en casse chameau ({@code ancreReconnue}) est publié
 * tel quel dans le contrat et le SDK, il compte donc aussi. Les politiques de l'ICP sont contrôlées par
 * {@code PolitiquesRedigeesTest} du service {@code confiance}.
 */
class TerminologieTest {

    static final Pattern INTERDIT = Pattern.compile("(?iu)(qualifiée?s?|reconnue?s?|certifiée?s?|qualified|recogni[sz]ed|certified)");

    static Stream<Path> surfaces() throws IOException {
        var traductions = new java.util.ArrayList<Path>();
        try (var projets = Files.list(Path.of("../web/projects"))) {
            for (Path projet : projets.toList()) {
                Path i18n = projet.resolve("public/i18n");
                if (Files.isDirectory(i18n)) {
                    try (var fichiers = Files.list(i18n)) {
                        fichiers.filter(f -> f.toString().endsWith(".json")).forEach(traductions::add);
                    }
                }
            }
        }
        try (var changements = Files.list(Path.of("src/main/resources/db/changelog/changes"))) {
            return Stream.of(Stream.of(Path.of("contrat/openapi-v1.json")), traductions.stream(), changements.toList().stream())
                    .flatMap(s -> s).sorted();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("surfaces")
    void aucune_surface_publique_ne_se_dit_qualifiee_ni_reconnue(Path surface) throws IOException {
        assertThat(INTERDIT.matcher(Files.readString(surface)).results().map(r -> r.group()).toList())
                .as("%s : termes réservés jusqu'à l'avis juridique (VS-205)", surface).isEmpty();
    }

    @Test
    void les_surfaces_controlees_comprennent_le_contrat_les_deux_interfaces_et_les_referentiels() throws IOException {
        List<String> noms = surfaces().map(p -> p.toString().replace('\\', '/')).toList();
        assertThat(noms).contains("contrat/openapi-v1.json", "../web/projects/portail/public/i18n/fr.json",
                "../web/projects/signataire/public/i18n/en.json", "src/main/resources/db/changelog/changes/002-referentiel-valeurs-initiales.sql");
    }

    /** Le motif attrape les formes fléchies, la casse chameau et l'anglais, et laisse passer le vocabulaire voisin. */
    @ParameterizedTest
    @ValueSource(strings = {"signature qualifiée", "QUALIFIÉS", "ancreReconnue", "non reconnue", "reconnus", "Qualified", "recognised",
            "recognized", "plateforme certifiée", "certified"})
    void le_motif_attrape_les_termes_reserves(String texte) {
        assertThat(INTERDIT.matcher(texte).find()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"qualification du cachet", "connu des lecteurs", "liste de confiance", "trusted anchor", "reconnaissance faciale",
            "certificat de cachet", "certification"})
    void le_motif_epargne_le_vocabulaire_voisin(String texte) {
        assertThat(INTERDIT.matcher(texte).find()).isFalse();
    }
}
