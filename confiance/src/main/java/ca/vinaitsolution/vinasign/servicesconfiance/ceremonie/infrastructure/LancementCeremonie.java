package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.ConduireCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.Ceremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ModeCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.Participant;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ScriptCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.NumerosDeSerieAleatoires;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lance une cérémonie depuis la ligne de commande du poste hors ligne (VS-154). Le PIN du module est lu à la console,
 * jamais en argument ni en variable d'environnement.
 */
public final class LancementCeremonie {

    private static final Set<String> OBLIGATOIRES = Set.of("script", "participants", "profils", "module", "etiquette",
            "condensat", "racine", "sortie", "mode");
    private static final Set<String> FACULTATIFS = Set.of("repetition", "certificat-racine");
    private static final Pattern ARGUMENT = Pattern.compile("--([a-z-]+)=(.*)", Pattern.DOTALL);

    private LancementCeremonie() {
    }

    /**
     * @param repetition       procès-verbal de la répétition à blanc, exigé en production
     * @param certificatRacine certificat de la racine, pour une cérémonie qui ne la crée pas (CRL semestrielle)
     */
    public record Arguments(Path script, Path participants, Path profils, Path module, String etiquette, String condensat,
                            String racine, Path sortie, ModeCeremonie mode, Optional<Path> repetition,
                            Optional<Path> certificatRacine) {

        public static Arguments lire(String... args) {
            Map<String, String> valeurs = new HashMap<>();
            for (String arg : args) {
                Matcher nomme = ARGUMENT.matcher(arg);
                if (!nomme.matches() || !OBLIGATOIRES.contains(nomme.group(1)) && !FACULTATIFS.contains(nomme.group(1))) {
                    throw new CeremonieRefusee("Argument inconnu ou mal formé (--nom=valeur attendu).");
                }
                valeurs.put(nomme.group(1), nomme.group(2));
            }
            if (!valeurs.keySet().containsAll(OBLIGATOIRES)) {
                throw new CeremonieRefusee("Arguments obligatoires : " + new java.util.TreeSet<>(OBLIGATOIRES) + ".");
            }
            return new Arguments(Path.of(valeurs.get("script")), Path.of(valeurs.get("participants")), Path.of(valeurs.get("profils")),
                    Path.of(valeurs.get("module")), valeurs.get("etiquette"), valeurs.get("condensat"), valeurs.get("racine"),
                    Path.of(valeurs.get("sortie")), mode(valeurs.get("mode")),
                    Optional.ofNullable(valeurs.get("repetition")).map(Path::of),
                    Optional.ofNullable(valeurs.get("certificat-racine")).map(Path::of));
        }

        private static ModeCeremonie mode(String valeur) {
            try {
                return ModeCeremonie.valueOf(valeur.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException inconnu) {
                throw new CeremonieRefusee("Mode : repetition ou production.");
            }
        }
    }

    /** La console de la cérémonie : saisies des officiants et annonces de l'outil. */
    public record Console(BufferedReader entree, PrintWriter sortie) {
    }

    public static ProcesVerbal executer(Arguments a, char[] pin, Console console, Clock horloge) {
        ScriptCeremonie script = DocumentsCeremonie.script(a.script());
        List<Participant> participants = DocumentsCeremonie.participants(a.participants());
        Ceremonie ceremonie = a.mode() == ModeCeremonie.PRODUCTION
                ? Ceremonie.production(script, participants, DocumentsCeremonie.procesVerbal(a.repetition()
                        .orElseThrow(() -> new CeremonieRefusee("La production exige --repetition=<procès-verbal>."))), horloge.instant())
                : Ceremonie.repetition(script, participants, horloge.instant());
        creer(a.sortie());
        var actions = new ActionsX509Ceremonie(new ActionsX509Ceremonie.Racine(a.racine(),
                ModuleRacine.ouvrir(a.module(), pin, a.etiquette()), a.condensat()),
                DocumentsCeremonie.profils(a.profils()),
                new ActionsX509Ceremonie.Sortie(a.sortie(), new NumerosDeSerieAleatoires(new SecureRandom()), horloge),
                a.certificatRacine().map(DocumentsCeremonie::certificat));
        var archive = new ArchivePvFichiers(a.sortie(), a.condensat(), actions::signataire);
        ProcesVerbal pv = new ConduireCeremonie(actions, new OfficiantsConsole(console.entree(), console.sortie()), archive, horloge)
                .conduire(ceremonie);
        console.sortie().printf("%nProcès-verbal clos (%s). Empreinte SHA-256 à reporter sur l'imprimé signé :%n%s%n",
                pv.mode(), pv.empreinte());
        console.sortie().flush();
        return pv;
    }

    private static void creer(Path dossier) {
        try {
            Files.createDirectories(dossier);
        } catch (IOException echec) {
            throw new CeremonieRefusee("Dossier de sortie impossible à créer.");
        }
    }
}
