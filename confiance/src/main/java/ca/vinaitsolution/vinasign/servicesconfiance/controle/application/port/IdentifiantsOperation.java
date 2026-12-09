package ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port;

import java.util.UUID;

/** Identifiants des opérations, injectés : jamais d'aléa direct dans un cas d'usage. */
public interface IdentifiantsOperation {

    UUID suivant();
}
