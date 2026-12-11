package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Verdict sur un export du journal (VS-155). Par ordre de gravité : chaîne rompue (une entrée modifiée, retirée ou
 * insérée), puis jeton d'ancrage invalide, puis sceau invalide ; sinon l'export est intègre.
 *
 * @param sceau absent pour un export du format 1, qui n'en a pas
 */
public record VerdictExport(String format, Etat etat, VerificationChaine chaine, List<ControleAncrage> ancrages,
                            Optional<ControleJeton> sceau) {

    /** Codes du contrat de l'API interne ; la console en tire ses libellés. */
    public enum Etat {
        INTEGRE("integre"), RUPTURE("rupture"), JETON_INVALIDE("jeton-invalide"), SCEAU_INVALIDE("sceau-invalide");

        private final String code;

        Etat(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    public VerdictExport {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(etat, "état");
        Objects.requireNonNull(chaine, "chaîne");
        Objects.requireNonNull(sceau, "sceau");
        ancrages = List.copyOf(ancrages);
    }

    public static VerdictExport etablir(String format, VerificationChaine chaine, List<ControleAncrage> ancrages,
                                        Optional<ControleJeton> sceau) {
        return new VerdictExport(format, etat(chaine, ancrages, sceau), chaine, ancrages, sceau);
    }

    private static Etat etat(VerificationChaine chaine, List<ControleAncrage> ancrages, Optional<ControleJeton> sceau) {
        if (!chaine.integre()) {
            return Etat.RUPTURE;
        }
        if (ancrages.stream().anyMatch(a -> !a.controle().valide())) {
            return Etat.JETON_INVALIDE;
        }
        return sceau.filter(s -> !s.valide()).isPresent() ? Etat.SCEAU_INVALIDE : Etat.INTEGRE;
    }

    /** Rang du premier jeton d'ancrage invalide, s'il y en a un. */
    public OptionalLong rangJetonInvalide() {
        return ancrages.stream().filter(a -> !a.controle().valide()).mapToLong(ControleAncrage::rang).findFirst();
    }
}
