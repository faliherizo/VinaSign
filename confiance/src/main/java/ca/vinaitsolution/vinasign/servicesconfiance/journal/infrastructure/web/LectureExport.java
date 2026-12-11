package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ExporterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.AncrageRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ExportRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lecture d'un export déposé pour vérification (VS-155) : formats 1 (entrées chaînées) et 2 (signé). Chaque champ est
 * validé par le domaine ; le nombre d'entrées et d'ancrages est borné. Un refus ne cite jamais le contenu reçu.
 */
public final class LectureExport {

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private final int elementsMax;

    /** @param elementsMax nombre maximal d'entrées, et d'ancrages, d'un export */
    public LectureExport(int elementsMax) {
        this.elementsMax = elementsMax;
    }

    /** Export reçu illisible : format inconnu, champ absent, mal typé ou refusé par le domaine. Message fixe. */
    public static final class ExportIllisible extends RuntimeException {
        ExportIllisible(Throwable cause) {
            super("Export du journal illisible : format, champ ou valeur invalide.", cause);
        }
    }

    public ExportRecu lire(byte[] corps) {
        try {
            return lire(JSON.readTree(corps));
        } catch (JacksonException | IllegalArgumentException | DateTimeException e) {
            throw new ExportIllisible(e);
        }
    }

    private ExportRecu lire(JsonNode racine) {
        String format = texte(racine, "format");
        if (JournalControleur.FORMAT_1.equals(format)) {
            return new ExportRecu(format, liste(racine, "entrees", LectureExport::entree), List.of(), Optional.empty());
        }
        if (!ExporterJournal.FORMAT.equals(format)) {
            throw new IllegalArgumentException("Format d'export inconnu.");
        }
        return new ExportRecu(format, liste(racine, "entrees", LectureExport::entree), liste(racine, "ancrages", LectureExport::ancrage),
                Optional.of(new ExportRecu.Sceau(base64(objet(racine, "sceau"), "jeton"))));
    }

    private <T> List<T> liste(JsonNode racine, String champ, Function<JsonNode, T> lecture) {
        JsonNode valeurs = racine.get(champ);
        if (valeurs == null || !valeurs.isArray() || valeurs.size() > elementsMax) {
            throw new IllegalArgumentException("Liste absente ou trop longue.");
        }
        List<T> lus = new ArrayList<>();
        valeurs.forEach(v -> lus.add(lecture.apply(v)));
        return lus;
    }

    private static Entree entree(JsonNode e) {
        return new Entree(entier(e, "rang"), Instant.parse(texte(e, "instant")), new CodeOperation(texte(e, "operation")),
                new Reference(texte(e, "acteur")), new Reference(texte(e, "objet")), details(objet(e, "details")),
                new Empreinte(texte(e, "precedente")), new Empreinte(texte(e, "empreinte")));
    }

    private static AncrageRecu ancrage(JsonNode a) {
        return new AncrageRecu(entier(a, "rang"), new Empreinte(texte(a, "tete")), base64(a, "jeton"));
    }

    private static Details details(JsonNode d) {
        Map<String, String> attributs = new TreeMap<>();
        d.properties().forEach(p -> attributs.put(p.getKey(), texte(d, p.getKey())));
        return new Details(attributs);
    }

    private static JsonNode objet(JsonNode n, String champ) {
        JsonNode v = n.get(champ);
        if (v == null || !v.isObject()) {
            throw new IllegalArgumentException("Objet attendu.");
        }
        return v;
    }

    private static String texte(JsonNode n, String champ) {
        JsonNode v = n.get(champ);
        if (v == null || !v.isString()) {
            throw new IllegalArgumentException("Texte attendu.");
        }
        return v.asString();
    }

    private static long entier(JsonNode n, String champ) {
        JsonNode v = n.get(champ);
        if (v == null || !v.canConvertToLong() || !v.isIntegralNumber()) {
            throw new IllegalArgumentException("Entier attendu.");
        }
        return v.asLong();
    }

    private static byte[] base64(JsonNode n, String champ) {
        return Base64.getDecoder().decode(texte(n, champ));
    }
}
