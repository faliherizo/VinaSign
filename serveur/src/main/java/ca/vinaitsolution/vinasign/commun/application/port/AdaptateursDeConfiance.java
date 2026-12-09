package ca.vinaitsolution.vinasign.commun.application.port;

import java.util.Set;

/** Adaptateurs de fournisseur de confiance configurés sur cette plateforme (VS-157) : seul l'un d'eux peut être choisi. */
public interface AdaptateursDeConfiance {

    Set<String> disponibles();
}
