package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Manifeste {@code politiques.sha256} écrit par {@code docs/conformite/politiques/publier.sh} à côté des PDF (VS-200) :
 * une ligne par document, {@code <sha256>  <fichier>.pdf  version <v>  date <AAAA-MM-JJ>} (la date est facultative,
 * les manifestes antérieurs n'en portent pas). La version annoncée n'est retenue que si l'empreinte de la ligne est celle
 * du PDF effectivement servi : un PDF remplacé sans republication ferait sinon afficher la version d'un autre document.
 */
final class ManifestePolitiques {

    static final String NOM = "politiques.sha256";
    private static final Pattern LIGNE = Pattern.compile(
            "([0-9a-f]{64}) +\\*?(\\S+) +version +(\\S+)(?: +date +(\\d{4}-\\d{2}-\\d{2}))? *");

    /** Ce que le manifeste dit d'un fichier. */
    record Mention(String empreinte, String version, Optional<LocalDate> date) {
    }

    private final Map<String, Mention> mentions;

    private ManifestePolitiques(Map<String, Mention> mentions) {
        this.mentions = mentions;
    }

    /** Manifeste du dossier, vide s'il n'y en a pas. */
    static ManifestePolitiques du(Path dossier) throws IOException {
        Path fichier = dossier.resolve(NOM);
        Map<String, Mention> lues = new HashMap<>();
        if (Files.isRegularFile(fichier)) {
            for (String ligne : Files.readAllLines(fichier, StandardCharsets.UTF_8)) {
                lire(ligne.strip(), lues);
            }
        }
        return new ManifestePolitiques(Map.copyOf(lues));
    }

    private static void lire(String ligne, Map<String, Mention> lues) {
        if (ligne.isEmpty()) {
            return;
        }
        Matcher m = LIGNE.matcher(ligne);
        if (!m.matches()) {
            throw new IllegalStateException("Ligne illisible dans le manifeste des politiques : « " + ligne + " ».");
        }
        lues.put(m.group(2), new Mention(m.group(1), m.group(3), Optional.ofNullable(m.group(4)).map(LocalDate::parse)));
    }

    /**
     * Ce que le manifeste dit du fichier {@code nom}, dont le contenu servi a pour SHA-256 {@code empreinte}.
     *
     * @throws IllegalStateException si le manifeste mentionne ce fichier avec une autre empreinte
     */
    Optional<Mention> mention(String nom, String empreinte) {
        Optional<Mention> mention = Optional.ofNullable(mentions.get(nom));
        if (mention.isPresent() && !mention.get().empreinte().equals(empreinte)) {
            throw new IllegalStateException("Le manifeste des politiques ne correspond pas au fichier « " + nom + " » : republier.");
        }
        return mention;
    }
}
