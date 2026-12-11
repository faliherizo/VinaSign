package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.Arrays;
import java.util.Objects;

/** Ancrage annoncé par un export reçu : rien n'en est cru tant que son jeton n'est pas vérifié. */
public record AncrageRecu(long rang, Empreinte tete, byte[] jeton) implements PointAncre {

    public AncrageRecu {
        Objects.requireNonNull(tete, "tête annoncée");
        jeton = Objects.requireNonNull(jeton, "jeton").clone();
        if (rang < 1) {
            throw new IllegalArgumentException("Le rang ancré commence à 1.");
        }
    }

    @Override
    public byte[] jeton() {
        return jeton.clone();
    }

    @Override
    public boolean equals(Object autre) {
        return autre instanceof AncrageRecu a && rang == a.rang && tete.equals(a.tete) && Arrays.equals(jeton, a.jeton);
    }

    @Override
    public int hashCode() {
        return Objects.hash(rang, tete, Arrays.hashCode(jeton));
    }

    @Override
    public String toString() {
        return "AncrageRecu[" + rang + ", " + jeton.length + " octets]";
    }
}
