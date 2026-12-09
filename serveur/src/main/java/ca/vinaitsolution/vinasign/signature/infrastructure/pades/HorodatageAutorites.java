package ca.vinaitsolution.vinasign.signature.infrastructure.pades;

import ca.vinaitsolution.vinasign.signature.application.port.Horodatage;
import java.io.IOException;
import java.time.Clock;
import org.bouncycastle.tsp.TimeStampToken;

/**
 * Horodatage par les autorités de la plateforme, dans leur ordre de préférence (VS-163 : VinaSign Time, site A puis
 * site B). Le jeton est rendu tel que l'autorité l'a émis.
 */
public class HorodatageAutorites implements Horodatage {

    private final AutoritesHorodatage autorites;

    public HorodatageAutorites(String adresses, Clock horloge) {
        this.autorites = AutoritesHorodatage.depuis(adresses, horloge);
    }

    @Override
    public Jeton horodater(byte[] empreinteSha256) {
        return lire(autorites.jeton(empreinteSha256));
    }

    static Jeton lire(TimeStampToken jeton) {
        try {
            return new Jeton(jeton.getEncoded(), jeton.getTimeStampInfo().getGenTime().toInstant(),
                    jeton.getTimeStampInfo().getSerialNumber().toString(16));
        } catch (IOException e) {
            throw new IllegalStateException("Jeton d'horodatage illisible.", e);
        }
    }
}
