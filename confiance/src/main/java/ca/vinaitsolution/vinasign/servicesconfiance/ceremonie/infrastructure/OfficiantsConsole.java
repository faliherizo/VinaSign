package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.Officiants;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.EtapeScript;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;

/** Annonce chaque étape et son résultat à la console de la cérémonie, puis demande l'exécutant et le témoin. */
public final class OfficiantsConsole implements Officiants {

    private final BufferedReader entree;
    private final PrintWriter sortie;

    public OfficiantsConsole(BufferedReader entree, PrintWriter sortie) {
        this.entree = entree;
        this.sortie = sortie;
    }

    @Override
    public Attestation attester(EtapeScript etape, String resultat) {
        sortie.printf("%nÉtape %s — %s%nRésultat : %s%n", etape.code(), etape.libelle(), resultat);
        return new Attestation(demander("Exécutant (" + etape.role() + ") : "), demander("Témoin : "));
    }

    @Override
    public void signaler(String refus) {
        sortie.println("Refusé : " + refus);
        sortie.flush();
    }

    private String demander(String invite) {
        sortie.print(invite);
        sortie.flush();
        try {
            String ligne = entree.readLine();
            if (ligne == null) {
                throw new CeremonieRefusee("Saisie interrompue : cérémonie arrêtée.");
            }
            return ligne.strip();
        } catch (IOException echec) {
            throw new CeremonieRefusee("Console illisible : cérémonie arrêtée.");
        }
    }
}
