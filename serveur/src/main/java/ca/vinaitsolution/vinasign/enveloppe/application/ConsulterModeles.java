package ca.vinaitsolution.vinasign.enveloppe.application;

import ca.vinaitsolution.vinasign.enveloppe.application.port.ModelesEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleIntrouvable;
import java.util.List;
import java.util.UUID;

/** Lecture des modèles de l'organisation de l'appelant (VS-062) ; ceux d'une autre organisation sont introuvables. */
public class ConsulterModeles {

    private final ServicesEnveloppe services;
    private final ModelesEnveloppe modeles;

    public ConsulterModeles(ServicesEnveloppe services, ModelesEnveloppe modeles) {
        this.services = services;
        this.modeles = modeles;
    }

    public List<ModeleEnveloppe> lister() {
        return modeles.derniers(services.appelant().organisation());
    }

    /** Dernière version, ou la version demandée si {@code version} n'est pas nulle. */
    public ModeleEnveloppe consulter(UUID id, Integer version) {
        var organisation = services.appelant().organisation();
        return (version == null ? modeles.dernier(organisation, id) : modeles.version(organisation, id, version))
                .orElseThrow(ModeleIntrouvable::new);
    }
}
