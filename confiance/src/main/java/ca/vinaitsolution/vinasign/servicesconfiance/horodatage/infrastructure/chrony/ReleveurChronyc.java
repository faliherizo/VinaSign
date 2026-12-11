package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.chrony;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ObservationSources;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.SourceTemps;
import java.util.List;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/**
 * Relève l'état de chrony par {@code chronyc -c -n} : {@code tracking} pour le décalage et la borne d'erreur,
 * {@code sources} et {@code authdata} pour compter les sources NTS retenues. Aucun interpréteur de commandes : le
 * programme et ses arguments sont passés tels quels, et une commande muette au-delà du délai est arrêtée.
 */
public final class ReleveurChronyc implements ReleveurSynchronisation, ObservationSources {

    private final Path chronyc;
    private final Duration delai;
    private final Clock horloge;

    public ReleveurChronyc(Path chronyc, Duration delai, Clock horloge) {
        this.chronyc = chronyc;
        this.delai = delai;
        this.horloge = horloge;
    }

    @Override
    public ReleveSynchronisation relever() {
        Instant le = horloge.instant();
        SortieChronyc.Suivi suivi = SortieChronyc.suivi(executer("tracking"));
        int sources = SortieChronyc.sourcesAuthentifiees(executer("sources"), executer("authdata"));
        return new ReleveSynchronisation(le, suivi.synchronisee(), suivi.decalage(), suivi.dispersionRacine(),
                suivi.delaiRacine(), sources);
    }

    /** Détail par source, pour la supervision : deux commandes de plus, aucune écriture. */
    @Override
    public List<SourceTemps> sources() {
        return SortieChronyc.sources(executer("sources"), executer("authdata"));
    }

    String executer(String commande) {
        try {
            Process processus = new ProcessBuilder(chronyc.toString(), "-c", "-n", commande)
                    .redirectError(Redirect.DISCARD).start();
            if (!processus.waitFor(delai.toMillis(), TimeUnit.MILLISECONDS)) {
                processus.destroyForcibly();
                throw new ReleveImpossible("chronyc " + commande + " : aucune réponse dans le délai.");
            }
            if (processus.exitValue() != 0) {
                throw new ReleveImpossible("chronyc " + commande + " : code de sortie " + processus.exitValue() + ".");
            }
            return new String(processus.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException echec) {
            throw new ReleveImpossible("chronyc " + commande + " : lancement impossible.", echec);
        } catch (InterruptedException interruption) {
            Thread.currentThread().interrupt();
            throw new ReleveImpossible("chronyc " + commande + " : relevé interrompu.", interruption);
        }
    }
}
