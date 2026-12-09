package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.JournalControle;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.EtatOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.util.Map;

/**
 * Consigne chaque étape d'une opération sensible (VS-156) : qui propose, qui approuve ou rejette, la nature et l'objet ;
 * les paramètres restent dans la table des opérations.
 */
public final class JournalControleConsigne implements JournalControle {

    private static final CodeOperation PROPOSEE = new CodeOperation("operation-sensible-proposee");
    private static final CodeOperation APPROUVEE = new CodeOperation("operation-sensible-approuvee");
    private static final CodeOperation REJETEE = new CodeOperation("operation-sensible-rejetee");

    private final ConsignerOperation consigner;

    public JournalControleConsigne(ConsignerOperation consigner) {
        this.consigner = consigner;
    }

    @Override
    public void proposee(OperationSensible o) {
        consigner.consigner(PROPOSEE, new Reference(o.proposition().par().reference()), new Reference(o.reference()),
                new Details(Map.of("nature", o.nature().code(), "objet", o.objet())));
    }

    @Override
    public void decidee(OperationSensible o) {
        consigner.consigner(o.etat() == EtatOperation.APPROUVEE ? APPROUVEE : REJETEE, new Reference(o.decision().orElseThrow().par().reference()),
                new Reference(o.reference()), new Details(Map.of("nature", o.nature().code(), "objet", o.objet())));
    }
}
