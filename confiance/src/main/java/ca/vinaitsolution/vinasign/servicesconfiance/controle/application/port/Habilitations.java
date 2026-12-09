package ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import java.util.Set;

/** Rôles actifs d'une personne (officier de sécurité, opérateur, auditeur) : codes du référentiel des rôles. */
public interface Habilitations {

    Set<String> roles(Decideur decideur);
}
