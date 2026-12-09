package ca.vinaitsolution.vinasign.confiance.domain;

import java.util.Arrays;

/**
 * Ce qu'une modification fait à la liste : invariant du rejeu, porté par du comportement. Le libellé affiché vient du
 * référentiel {@code operation-liste-confiance}, sous le même code.
 */
public enum OperationListe {

    AJOUT("ajout") {
        @Override
        ListeDeConfiance appliquer(ListeDeConfiance liste, AncreDeConfiance ancre) {
            return liste.ajouter(ancre);
        }
    },
    RETRAIT("retrait") {
        @Override
        ListeDeConfiance appliquer(ListeDeConfiance liste, AncreDeConfiance ancre) {
            return liste.retirer(ancre.empreinte());
        }
    };

    private final String code;

    OperationListe(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    abstract ListeDeConfiance appliquer(ListeDeConfiance liste, AncreDeConfiance ancre);

    public static OperationListe deCode(String code) {
        return Arrays.stream(values()).filter(o -> o.code.equals(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Opération de liste inconnue : " + code + "."));
    }
}
