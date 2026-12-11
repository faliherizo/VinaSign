package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.VerificationJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.AncrageRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleAncrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ExportRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.SceauExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerdictExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import java.util.List;
import java.util.Optional;

/**
 * Vérifie un export déposé (VS-155) sans rien croire de ce qu'il déclare : la chaîne est recalculée, chaque jeton
 * d'ancrage doit attester l'empreinte de l'entrée à son rang, et le sceau l'empreinte canonique recalculée de l'export.
 */
public class VerifierExport {

    private final VerificationJeton jetons;

    public VerifierExport(VerificationJeton jetons) {
        this.jetons = jetons;
    }

    public VerdictExport verifier(ExportRecu export) {
        VerificationChaine chaine = VerificationChaine.extrait(export.entrees());
        List<ControleAncrage> ancrages = export.ancrages().stream().map(a -> new ControleAncrage(a.rang(), controler(a, export))).toList();
        Optional<ControleJeton> sceau = export.sceau().map(s -> jetons.verifier(s.jeton(),
                SceauExport.empreinte(export.format(), export.entrees(), export.ancrages())));
        return VerdictExport.etablir(export.format(), chaine, ancrages, sceau);
    }

    private ControleJeton controler(AncrageRecu ancrage, ExportRecu export) {
        return ControleAncrage.position(ancrage, export.entrees()).<ControleJeton>map(ControleJeton.Invalide::new)
                .orElseGet(() -> jetons.verifier(ancrage.jeton(), ancrage.tete()));
    }
}
