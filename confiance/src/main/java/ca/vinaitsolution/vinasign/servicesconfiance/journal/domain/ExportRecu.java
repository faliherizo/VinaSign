package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Export du journal déposé pour vérification, lu sans rien en croire : entrées, ancrages annoncés, jeton du sceau. Un
 * export du format 1 n'a ni ancrage ni sceau.
 */
public record ExportRecu(String format, List<Entree> entrees, List<AncrageRecu> ancrages, Optional<Sceau> sceau) {

    public ExportRecu {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(sceau, "sceau");
        entrees = List.copyOf(entrees);
        ancrages = List.copyOf(ancrages);
    }

    /** Jeton du sceau tel que reçu. */
    public record Sceau(byte[] jeton) {

        public Sceau {
            jeton = Objects.requireNonNull(jeton, "jeton du sceau").clone();
        }

        @Override
        public byte[] jeton() {
            return jeton.clone();
        }

        @Override
        public boolean equals(Object autre) {
            return autre instanceof Sceau s && java.util.Arrays.equals(jeton, s.jeton);
        }

        @Override
        public int hashCode() {
            return java.util.Arrays.hashCode(jeton);
        }

        @Override
        public String toString() {
            return "Sceau[" + jeton.length + " octets]";
        }
    }
}
