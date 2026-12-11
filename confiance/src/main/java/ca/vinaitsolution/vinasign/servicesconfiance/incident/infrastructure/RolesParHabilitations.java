package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.Habilitations;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.RolesDeclarant;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Declarant;
import java.util.Set;

/**
 * Rôles du déclarant lus par le port des habilitations du double contrôle : une seule source des habilitations du
 * personnel, sans lire ses tables depuis un autre contexte.
 */
public final class RolesParHabilitations implements RolesDeclarant {

    private final Habilitations habilitations;

    public RolesParHabilitations(Habilitations habilitations) {
        this.habilitations = habilitations;
    }

    @Override
    public Set<String> roles(Declarant declarant) {
        return habilitations.roles(new Decideur(declarant.identifiant()));
    }
}
