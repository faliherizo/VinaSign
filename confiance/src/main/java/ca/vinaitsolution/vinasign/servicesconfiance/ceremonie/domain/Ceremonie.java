package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Cérémonie de clés en cours (VS-154). Elle s'ouvre si chaque rôle du script est tenu ; en production, seulement après
 * une répétition à blanc complète du même script. Les étapes se font dans l'ordre, chacune exécutée par une personne
 * qui en tient le rôle et attestée par un témoin distinct de l'exécutant.
 */
public final class Ceremonie {

    private final ScriptCeremonie script;
    private final ModeCeremonie mode;
    private final Instant debut;
    private final List<Participant> participants;
    private final Map<String, Participant> parIdentifiant;
    private final List<EtapeRealisee> realisees = new ArrayList<>();

    private Ceremonie(ScriptCeremonie script, ModeCeremonie mode, Instant debut, List<Participant> participants) {
        this.script = script;
        this.mode = mode;
        this.debut = debut;
        this.participants = List.copyOf(participants);
        this.parIdentifiant = this.participants.stream().collect(Collectors.toMap(Participant::identifiant, Function.identity()));
    }

    public static Ceremonie repetition(ScriptCeremonie script, List<Participant> participants, Instant debut) {
        return ouvrir(script, participants, ModeCeremonie.REPETITION, debut);
    }

    public static Ceremonie production(ScriptCeremonie script, List<Participant> participants, ProcesVerbal repetition, Instant debut) {
        if (repetition.mode() != ModeCeremonie.REPETITION || !repetition.empreinteScript().equals(script.empreinte())
                || repetition.etapes().size() != script.etapes().size()) {
            throw new CeremonieRefusee("La production exige la répétition à blanc complète de ce même script.");
        }
        return ouvrir(script, participants, ModeCeremonie.PRODUCTION, debut);
    }

    private static Ceremonie ouvrir(ScriptCeremonie script, List<Participant> participants, ModeCeremonie mode, Instant debut) {
        if (new HashSet<>(participants.stream().map(Participant::identifiant).toList()).size() != participants.size()) {
            throw new CeremonieRefusee("Deux participants portent le même identifiant.");
        }
        for (String role : script.rolesRequis()) {
            if (participants.stream().noneMatch(p -> p.tient(role))) {
                throw new CeremonieRefusee("Rôle « " + role + " » non tenu : la cérémonie ne peut s'ouvrir.");
            }
        }
        return new Ceremonie(script, mode, debut, participants);
    }

    public ModeCeremonie mode() {
        return mode;
    }

    public Optional<EtapeScript> prochaine() {
        return realisees.size() < script.etapes().size() ? Optional.of(script.etapes().get(realisees.size())) : Optional.empty();
    }

    public void consigner(String etape, String executant, String temoin, String resultat, Instant le) {
        EtapeScript attendue = prochaine().orElseThrow(() -> new CeremonieRefusee("Toutes les étapes sont faites."));
        if (!attendue.code().equals(etape)) {
            throw new CeremonieRefusee("Étape attendue : " + attendue.code() + ".");
        }
        exiger(executant, attendue.role());
        exiger(temoin, script.roleTemoin());
        if (executant.equals(temoin)) {
            throw new CeremonieRefusee("Le témoin d'une étape n'en est pas l'exécutant.");
        }
        realisees.add(new EtapeRealisee(etape, executant, temoin, resultat, le));
    }

    private void exiger(String identifiant, String role) {
        Participant p = parIdentifiant.get(identifiant);
        if (p == null || !p.tient(role)) {
            throw new CeremonieRefusee("« " + identifiant + " » ne tient pas le rôle « " + role + " ».");
        }
    }

    public ProcesVerbal cloturer(Instant fin) {
        if (prochaine().isPresent()) {
            throw new CeremonieRefusee("Étapes restantes : la cérémonie ne peut être close.");
        }
        return new ProcesVerbal(script.code(), script.version(), script.empreinte(), mode, debut, fin, participants, realisees);
    }
}
