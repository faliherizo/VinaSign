package ca.vinaitsolution.vinasign.servicesconfiance;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.RoutePublique;

/**
 * Chaque route servie par le connecteur public figure, motivée, dans securite/donnees/surface-publique-confiance.json,
 * et chaque entrée de ce fichier correspond à une route publique réelle : ni route publique oubliée, ni motivation
 * orpheline.
 */
class SurfacePubliqueTest {

    private static final Path SURFACE = Path.of("..", "securite", "donnees", "surface-publique-confiance.json");

    @Test
    void routes_publiques_et_surface_declaree_coincident() throws Exception {
        JsonNode operations = new ObjectMapper().readTree(SURFACE.toFile()).path("operations");
        List<String> routes = routesPubliques();
        assertThat(routes).isNotEmpty();
        for (String route : routes) {
            assertThat(operations).as("route publique non déclarée : " + route)
                    .anyMatch(op -> Pattern.compile(op.path("motif").asText()).matcher(route).matches());
        }
        for (JsonNode op : operations) {
            assertThat(op.path("raison").asText()).as("raison de " + op.path("motif")).isNotBlank();
            assertThat(op.path("protection").asText()).as("protection de " + op.path("motif")).isNotBlank();
            assertThat(routes).as("entrée sans route publique : " + op.path("motif"))
                    .anyMatch(route -> Pattern.compile(op.path("motif").asText()).matcher(route).matches());
        }
    }

    private static List<String> routesPubliques() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<String> routes = new ArrayList<>();
        for (var candidat : scanner.findCandidateComponents("ca.vinaitsolution.vinasign.servicesconfiance")) {
            for (var methode : Class.forName(candidat.getBeanClassName()).getDeclaredMethods()) {
                RequestMapping correspondance = AnnotatedElementUtils.findMergedAnnotation(methode, RequestMapping.class);
                if (methode.isAnnotationPresent(RoutePublique.class) && correspondance != null) {
                    for (var verbe : correspondance.method()) {
                        for (String chemin : correspondance.path()) {
                            routes.add(verbe.name() + " " + chemin);
                        }
                    }
                }
            }
        }
        return routes;
    }
}
