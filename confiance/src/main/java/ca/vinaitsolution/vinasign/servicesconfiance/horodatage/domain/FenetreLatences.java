package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/**
 * Latences des demandes d'horodatage sur une fenêtre glissante (VS-164 : p95 et volume pour la supervision), en mémoire
 * bornée quel que soit le débit :
 * <ul>
 *   <li>le nombre de demandes est exact à la seconde près : un compteur par seconde de la fenêtre ;</li>
 *   <li>le p95 porte sur les {@code capacite} dernières latences de la fenêtre (anneau) : au-delà de ce débit, sur les
 *   plus récentes seulement.</li>
 * </ul>
 * Objet à état par nature (une mesure qui s'accumule) ; l'instant est toujours fourni par l'appelant, jamais lu ici.
 * Sûr entre fils d'exécution.
 */
public final class FenetreLatences {

    /** Volume et p95 (rang le plus proche) ; p95 absent sans demande dans la fenêtre. */
    public record Resume(long demandes, Optional<Duration> p95) {
        public Resume {
            Objects.requireNonNull(p95, "p95");
        }
    }

    private static final long NANOS = 1_000_000_000L;
    private static final long JOUR = 86_400;

    private final Duration fenetre;
    private final long[] fins;
    private final long[] latences;
    /** Seconde de chaque case ; une case jamais écrite garde un compte nul, sa seconde initiale (0) est donc sans effet. */
    private final long[] secondes;
    private final long[] comptes;
    private int prochain;
    private int occupes;

    /**
     * @param fenetre  durée glissante, d'une seconde à un jour
     * @param capacite latences gardées pour le p95, au moins une
     */
    public FenetreLatences(Duration fenetre, int capacite) {
        Objects.requireNonNull(fenetre, "fenêtre");
        if (fenetre.getSeconds() < 1 || fenetre.getSeconds() > JOUR || capacite < 1) {
            throw new IllegalArgumentException("Fenêtre d'une seconde à un jour, capacité d'au moins une latence.");
        }
        this.fenetre = fenetre;
        this.fins = new long[capacite];
        this.latences = new long[capacite];
        this.secondes = new long[(int) fenetre.getSeconds()];
        this.comptes = new long[secondes.length];
    }

    public Duration fenetre() {
        return fenetre;
    }

    /** @param latence durée de traitement ; négative (horloge reculée), elle compte pour zéro */
    public synchronized void enregistrer(Instant fin, Duration latence) {
        fins[prochain] = nanos(fin);
        latences[prochain] = Math.max(0, latence.toNanos());
        prochain = (prochain + 1) % fins.length;
        occupes = Math.min(occupes + 1, fins.length);
        long seconde = fin.getEpochSecond();
        int indice = (int) Math.floorMod(seconde, secondes.length);
        if (secondes[indice] != seconde) {
            secondes[indice] = seconde;
            comptes[indice] = 0;
        }
        comptes[indice]++;
    }

    public synchronized Resume resume(Instant maintenant) {
        return new Resume(demandes(maintenant.getEpochSecond()), p95(nanos(maintenant) - fenetre.toNanos()));
    }

    private long demandes(long seconde) {
        long total = 0;
        for (int i = 0; i < secondes.length; i++) {
            if (secondes[i] > seconde - secondes.length && secondes[i] <= seconde) {
                total += comptes[i];
            }
        }
        return total;
    }

    private Optional<Duration> p95(long depuis) {
        long[] retenues = new long[occupes];
        int n = 0;
        for (int i = 0; i < occupes; i++) {
            if (fins[i] > depuis) {
                retenues[n++] = latences[i];
            }
        }
        if (n == 0) {
            return Optional.empty();
        }
        Arrays.sort(retenues, 0, n);
        int rang = (int) Math.ceil(0.95 * n);
        return Optional.of(Duration.ofNanos(retenues[rang - 1]));
    }

    private static long nanos(Instant instant) {
        return instant.getEpochSecond() * NANOS + instant.getNano();
    }
}
