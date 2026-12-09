package ca.vinaitsolution.vinasign.confiance.domain;

/** Une étape du cachet demandée depuis un état qui ne la permet pas (ex. émettre un cachet non déposé). */
public class TransitionCachetRefusee extends RuntimeException {

    public TransitionCachetRefusee(EtatCachet actuel, EtatCachet attendu) {
        super("Cachet à l'état « " + actuel.code() + " » : l'étape exige « " + attendu.code() + " ».");
    }
}
