package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite;
import java.util.List;

/** État de chaque site des services de confiance ; un site qui ne répond pas est rendu injoignable, jamais omis. */
public interface SupervisionConfiance {

    List<SupervisionSite> sites();
}
