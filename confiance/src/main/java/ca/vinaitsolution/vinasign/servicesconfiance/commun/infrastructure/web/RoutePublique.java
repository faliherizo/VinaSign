package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marque une route servie aussi par le connecteur public, sans authentification. Toute autre route y répond 404.
 * La raison doit figurer dans securite/donnees/surface-publique.json ; un test vérifie la correspondance.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RoutePublique {

    /** Pourquoi cette route est publique (repris dans la surface publique motivée). */
    String raison();
}
