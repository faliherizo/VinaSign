package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/** Une rupture se publie avec son rang : c'est l'information qu'un auditeur doit pouvoir lire dans la réponse. */
class JournalControleurTest {

    @Test
    void une_chaine_rompue_est_publiee_avec_le_rang_fautif() {
        Empreinte tete = Empreinte.calculer("tete");
        var publiee = JournalControleur.Verification.de(new VerificationChaine(false, 7, OptionalLong.of(5), tete, 5));
        assertThat(publiee).isEqualTo(new JournalControleur.Verification(false, 7, 5L, tete.hex()));
    }
}
