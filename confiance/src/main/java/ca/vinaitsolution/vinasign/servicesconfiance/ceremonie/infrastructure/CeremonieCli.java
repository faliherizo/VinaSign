package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import java.io.BufferedReader;
import java.time.Clock;

/**
 * Point d'entrée de l'outil de cérémonie : {@code java -cp vinasign-confiance.jar -Dloader.main=…CeremonieCli
 * org.springframework.boot.loader.launch.PropertiesLauncher --script=… --mode=repetition}. Aucune logique ici.
 */
public final class CeremonieCli {

    private CeremonieCli() {
    }

    public static void main(String[] args) {
        java.io.Console console = System.console();
        if (console == null) {
            throw new IllegalStateException("La cérémonie se conduit à une console interactive.");
        }
        char[] pin = console.readPassword("PIN du module : ");
        LancementCeremonie.executer(LancementCeremonie.Arguments.lire(args), pin,
                new LancementCeremonie.Console(new BufferedReader(console.reader()), console.writer()), Clock.systemUTC());
    }
}
