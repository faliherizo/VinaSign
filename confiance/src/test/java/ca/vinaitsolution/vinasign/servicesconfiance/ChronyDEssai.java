package ca.vinaitsolution.vinasign.servicesconfiance;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Faux chronyc : un script qui rend, pour {@code -c -n <commande>}, le contenu de {@code <commande>.csv} de son dossier.
 * Les sorties imitent celles de chrony 4 (CSV, adresses numériques).
 */
public final class ChronyDEssai {

    public final Path chronyc;

    public ChronyDEssai() {
        try {
            Path dossier = Files.createTempDirectory("chrony-essai");
            chronyc = dossier.resolve("chronyc");
            Files.writeString(chronyc, "#!/bin/sh\nexec cat \"$(dirname \"$0\")/$3.csv\"\n");
            Files.setPosixFilePermissions(chronyc, PosixFilePermissions.fromString("rwx------"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Synchronisé, décalage de 2 µs et délai racine nul : la borne d'erreur est 2 µs + la dispersion donnée. */
    public static ChronyDEssai synchronisee(int sourcesNts, String dispersionSecondes) {
        return new ChronyDEssai().ecrire(tracking("-0.000002000", "0.000000000", dispersionSecondes, "Normal"), sourcesNts);
    }

    public static String tracking(String decalage, String delai, String dispersion, String etat) {
        return "50544200,192.0.2.10,1,1765000000.123456789," + decalage + ",0.000001000,0.000003000,-12.5,0.001,0.02,"
                + delai + "," + dispersion + ",64.4," + etat + "\n";
    }

    /** Sources retenues NTS (192.0.2.1…), plus une source retenue sans NTS et une source NTS écartée, qui ne comptent pas. */
    public ChronyDEssai ecrire(String tracking, int sourcesNts) {
        String retenues = IntStream.rangeClosed(1, sourcesNts)
                .mapToObj(i -> "^," + (i == 1 ? "*" : "+") + ",192.0.2." + i + ",1,6,377,12,-0.000012,-0.000013,0.000020\n")
                .collect(Collectors.joining());
        String nts = IntStream.rangeClosed(1, sourcesNts).mapToObj(i -> "192.0.2." + i + ",NTS,1,15,256,33m,0,0,8,100\n")
                .collect(Collectors.joining());
        return ecrireBrut(tracking,
                retenues + "^,+,198.51.100.1,1,6,377,12,0.0,0.0,0.0\n^,-,198.51.100.2,1,6,377,12,0.0,0.0,0.0\n",
                nts + "198.51.100.1,-,0,0,0,-,0,0,0,0\n198.51.100.2,NTS,1,15,256,33m,0,0,8,100\n");
    }

    public ChronyDEssai ecrireBrut(String tracking, String sources, String authdata) {
        try {
            Files.writeString(chronyc.resolveSibling("tracking.csv"), tracking);
            Files.writeString(chronyc.resolveSibling("sources.csv"), sources);
            Files.writeString(chronyc.resolveSibling("authdata.csv"), authdata);
            return this;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Plus de sortie : chronyc échoue (fichier absent, code de sortie non nul). */
    public void muet() {
        try {
            Files.deleteIfExists(chronyc.resolveSibling("tracking.csv"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
