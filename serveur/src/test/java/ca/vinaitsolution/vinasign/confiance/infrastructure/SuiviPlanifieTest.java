package ca.vinaitsolution.vinasign.confiance.infrastructure;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import ca.vinaitsolution.vinasign.confiance.application.SuivreCachetsOrganisation;
import org.junit.jupiter.api.Test;

/** VS-171 — le passage planifié délègue au suivi des cachets, une fois par déclenchement. */
class SuiviPlanifieTest {

    @Test
    void chaque_declenchement_fait_un_passage_du_suivi() {
        SuivreCachetsOrganisation suivi = mock(SuivreCachetsOrganisation.class);
        CachetsOrganisationConfiguration.SuiviPlanifie planifie = new CachetsOrganisationConfiguration().suiviCachetsPlanifie(suivi);
        planifie.suivre();
        verify(suivi).executer();
        verifyNoMoreInteractions(suivi);
    }
}
