package ca.vinaitsolution.vinasign.signature.infrastructure.pades;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Clock;
import org.bouncycastle.tsp.TimeStampToken;
import org.junit.jupiter.api.Test;

/** VS-165 — le port d'horodatage des applications : sans autorité, rien n'est émis ; un jeton illisible est signalé. */
class HorodatageAutoritesTest {

    @Test
    void sans_autorite_configuree_l_horodatage_echoue() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new HorodatageAutorites("", Clock.systemUTC()).horodater(new byte[32]));
        assertTrue(e.getMessage().contains("Aucune autorité"));
    }

    @Test
    void un_jeton_illisible_est_signale_sans_etre_rendu() throws Exception {
        TimeStampToken jeton = mock(TimeStampToken.class);
        IOException illisible = new IOException("DER");
        when(jeton.getEncoded()).thenThrow(illisible);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> HorodatageAutorites.lire(jeton));
        assertSame(illisible, e.getCause());
    }
}
