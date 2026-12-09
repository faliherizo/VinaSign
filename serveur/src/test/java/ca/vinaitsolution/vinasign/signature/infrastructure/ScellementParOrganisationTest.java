package ca.vinaitsolution.vinasign.signature.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-157, VS-171 : le document final d'une organisation est scellé par le cachet retenu pour elle, pas par un autre. */
class ScellementParOrganisationTest {

    @Test
    void le_pdf_est_scelle_par_le_cachet_de_son_organisation() {
        IdentifiantOrganisation nord = new IdentifiantOrganisation(UUID.randomUUID());
        Cachet sien = mock(Cachet.class);
        when(sien.scellerPdf(new byte[] {1}, "VinaSign e-1")).thenReturn(new byte[] {2});
        Cachet autre = mock(Cachet.class);

        var scellement = new ScellementParOrganisation(organisation -> organisation.equals(nord) ? sien : autre);

        assertThat(scellement.scellerPdf(nord, new byte[] {1}, "VinaSign e-1")).containsExactly(2);
    }
}
