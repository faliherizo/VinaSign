package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Set;
import java.util.List;
import java.util.Objects;

/**
 * Procès-verbal d'une cérémonie close (VS-154). Sa forme canonique est ce que signent la clé de la cérémonie et, sur
 * papier, chaque participant ; son empreinte seule est consignée au journal des opérations.
 */
public record ProcesVerbal(String script, String version, String empreinteScript, ModeCeremonie mode, Instant debut,
                           Instant fin, List<Participant> participants, List<EtapeRealisee> etapes) {

    public ProcesVerbal {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(debut, "début");
        Objects.requireNonNull(fin, "fin");
        participants = List.copyOf(participants);
        etapes = List.copyOf(etapes);
    }

    /** Une ligne par élément, champs séparés par « | » ; aucun champ n'en contient (contraint à la saisie). */
    public String texte() {
        StringBuilder t = new StringBuilder("PROCES-VERBAL|").append(script).append('|').append(version).append('|')
                .append(empreinteScript).append('|').append(mode).append('|').append(debut).append('|').append(fin);
        participants.forEach(p -> t.append("\nPARTICIPANT|").append(p.identifiant()).append('|').append(p.nom()).append('|')
                .append(String.join(",", p.roles())));
        etapes.forEach(e -> t.append("\nETAPE|").append(e.etape()).append('|').append(e.executant()).append('|')
                .append(e.temoin()).append('|').append(e.le()).append('|').append(e.resultat()));
        return t.append('\n').toString();
    }

    /** Relit un procès-verbal déposé (celui de la répétition, présenté à la production). */
    public static ProcesVerbal depuisTexte(String texte) {
        String[] lignes = texte.split("\n");
        String[] entete = champs(lignes[0], "PROCES-VERBAL", 7);
        List<Participant> participants = new ArrayList<>();
        List<EtapeRealisee> etapes = new ArrayList<>();
        try {
            for (int i = 1; i < lignes.length; i++) {
                if (lignes[i].startsWith("PARTICIPANT|")) {
                    String[] p = champs(lignes[i], "PARTICIPANT", 4);
                    participants.add(new Participant(p[1], p[2], Set.of(p[3].split(","))));
                } else {
                    String[] e = champs(lignes[i], "ETAPE", 6);
                    etapes.add(new EtapeRealisee(e[1], e[2], e[3], e[5], Instant.parse(e[4])));
                }
            }
            return new ProcesVerbal(entete[1], entete[2], entete[3], ModeCeremonie.valueOf(entete[4]), Instant.parse(entete[5]),
                    Instant.parse(entete[6]), participants, etapes);
        } catch (DateTimeParseException | IllegalArgumentException illisible) {
            throw new CeremonieRefusee("Procès-verbal illisible.");
        }
    }

    private static String[] champs(String ligne, String type, int nombre) {
        String[] champs = ligne.split("\\|", -1);
        if (champs.length != nombre || !champs[0].equals(type)) {
            throw new CeremonieRefusee("Procès-verbal illisible.");
        }
        return champs;
    }

    public String empreinte() {
        return ScriptCeremonie.sha256(texte());
    }
}
