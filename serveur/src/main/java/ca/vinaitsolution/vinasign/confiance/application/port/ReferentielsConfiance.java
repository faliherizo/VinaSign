package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.ValeurReferentielConfiance;
import java.util.List;

/** Référentiels tenus par les services de confiance (motifs de révocation, types d'opération, états des services). */
public interface ReferentielsConfiance {

    List<ValeurReferentielConfiance> valeurs(String type);
}
