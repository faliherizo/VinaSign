package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.Officiants;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.Ceremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.EtapeScript;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.NatureEtape;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.Participant;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ScriptCeremonie;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConduireCeremonieTest {

    private static final Instant T = Instant.parse("2026-12-06T14:00:00Z");
    private static final ScriptCeremonie SCRIPT = new ScriptCeremonie("s", "1", "temoin", List.of(
            new EtapeScript("a", "Première", NatureEtape.MANUELLE, "officier", Map.of()),
            new EtapeScript("b", "Seconde", NatureEtape.RACINE_AUTO_SIGNEE, "officier", Map.of())));
    private static final List<Participant> PRESENTS = List.of(new Participant("o", "Officier ESSAI", Set.of("officier")),
            new Participant("t", "Témoin ESSAI", Set.of("temoin")));

    private final List<String> executees = new ArrayList<>();
    private final List<String> refus = new ArrayList<>();
    private final List<ProcesVerbal> deposes = new ArrayList<>();
    private final Deque<Officiants.Attestation> reponses = new ArrayDeque<>();
    private final List<String> resultatsVus = new ArrayList<>();

    private ConduireCeremonie conduite() {
        Officiants officiants = new Officiants() {
            @Override
            public Attestation attester(EtapeScript etape, String resultat) {
                resultatsVus.add(etape.code() + "=" + resultat);
                return reponses.removeFirst();
            }

            @Override
            public void signaler(String message) {
                refus.add(message);
            }
        };
        return new ConduireCeremonie(e -> {
            executees.add(e.code());
            return "fait-" + e.code();
        }, officiants, deposes::add, Clock.fixed(T, ZoneOffset.UTC));
    }

    @Test
    void chaque_etape_est_executee_une_fois_attestee_puis_le_proces_verbal_est_depose() {
        reponses.add(new Officiants.Attestation("o", "o"));
        reponses.add(new Officiants.Attestation("o", "t"));
        reponses.add(new Officiants.Attestation("o", "t"));
        ProcesVerbal pv = conduite().conduire(Ceremonie.repetition(SCRIPT, PRESENTS, T));
        assertThat(executees).containsExactly("a", "b");
        assertThat(resultatsVus).containsExactly("a=fait-a", "a=fait-a", "b=fait-b");
        assertThat(refus).containsExactly("« o » ne tient pas le rôle « temoin ».");
        assertThat(deposes).containsExactly(pv);
        assertThat(pv.etapes()).extracting(e -> e.resultat() + "@" + e.le()).containsExactly("fait-a@" + T, "fait-b@" + T);
        assertThat(pv.fin()).isEqualTo(T);
    }

    @Test
    void apres_trois_attestations_refusees_la_ceremonie_s_arrete_sans_proces_verbal() {
        for (int i = 0; i < ConduireCeremonie.ESSAIS; i++) {
            reponses.add(new Officiants.Attestation("t", "o"));
        }
        assertThatThrownBy(() -> conduite().conduire(Ceremonie.repetition(SCRIPT, PRESENTS, T)))
                .isInstanceOf(CeremonieRefusee.class).hasMessage("« t » ne tient pas le rôle « officier ».");
        assertThat(executees).containsExactly("a");
        assertThat(refus).hasSize(3);
        assertThat(deposes).isEmpty();
    }
}
