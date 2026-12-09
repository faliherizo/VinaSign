package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc;

import java.util.Map;

/** AC en ligne dont la clé est ouverte dans le module, par code : ouvertes une fois, partagées par les fabriques. */
public record AutoritesEnLigne(Map<String, AutoriteChargee> parCode) {
}
