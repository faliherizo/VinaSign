package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.EtapeScript;

/** Exécute l'action d'une étape (signature dans le module, constat manuel) et rend ce qu'elle a produit. */
public interface ActionsCeremonie {

    /** @return résultat à consigner : empreinte SHA-256 du produit, ou constat */
    String executer(EtapeScript etape);
}
