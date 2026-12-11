package ca.vinaitsolution.vinasign.confiance.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Ancres de confiance de l'ICP Vina, telles que les services de confiance les publient (VS-175) : certificats d'AC avec
 * leur empreinte, listes de révocation avec leur prochaine mise à jour, documents de politique avec leur version. Ce
 * que quiconque doit pouvoir récupérer et authentifier avant d'installer la racine VinaSign.
 */
public record AncresPubliees(List<Certificat> certificats, List<Revocation> revocations, List<Politique> politiques) {

    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    public AncresPubliees {
        certificats = List.copyOf(certificats);
        revocations = List.copyOf(revocations);
        politiques = List.copyOf(politiques);
    }

    /** Certificat d'AC : nom affiché (nom commun du sujet), empreinte SHA-256 du DER en minuscules, fin de validité. */
    public record Certificat(CodePublication code, String nom, String empreinteSha256, Instant fin, FichierPublie fichier) {

        public Certificat {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(fin, "fin de validité");
            Objects.requireNonNull(fichier, "fichier");
            if (nom == null || nom.isBlank()) {
                throw new IllegalArgumentException("Un certificat publié a un nom.");
            }
            empreinteSha256 = empreinteSha256 == null ? "" : empreinteSha256.toLowerCase(Locale.ROOT);
            if (!SHA256.matcher(empreinteSha256).matches()) {
                throw new IllegalArgumentException("Empreinte SHA-256 attendue : 64 caractères hexadécimaux.");
            }
        }
    }

    /** Liste de révocation d'une AC ; sa prochaine mise à jour, si la liste en annonce une. */
    public record Revocation(CodePublication autorite, Optional<Instant> prochaineMiseAJour, FichierPublie fichier) {

        public Revocation {
            Objects.requireNonNull(autorite, "autorité");
            Objects.requireNonNull(prochaineMiseAJour, "prochaine mise à jour");
            Objects.requireNonNull(fichier, "fichier");
        }
    }

    /** Document de politique ; version et date absentes quand le service ne les atteste pas. */
    public record Politique(CodePublication code, Optional<String> version, Optional<LocalDate> date, FichierPublie fichier) {

        public Politique {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(version, "version");
            Objects.requireNonNull(date, "date");
            Objects.requireNonNull(fichier, "fichier");
        }
    }
}
