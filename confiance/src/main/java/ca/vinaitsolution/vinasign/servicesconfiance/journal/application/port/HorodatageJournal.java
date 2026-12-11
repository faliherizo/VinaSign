package ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import java.util.List;

/** VinaSign Time vu du journal : un jeton sur une empreinte, et la chaîne de la TSA pour vérifier hors ligne. */
public interface HorodatageJournal {

    /** @throws HorodatageIndisponible si la TSA refuse d'émettre (horloge hors tolérance, module indisponible) */
    JetonHorodatage horodater(Empreinte empreinte);

    /** Certificats des unités d'horodatage et de leurs AC, en DER. */
    List<byte[]> certificats();

    final class HorodatageIndisponible extends RuntimeException {
        public HorodatageIndisponible(String raison, Throwable cause) {
            super("VinaSign Time n'a pas émis de jeton : " + raison + ".", cause);
        }
    }
}
