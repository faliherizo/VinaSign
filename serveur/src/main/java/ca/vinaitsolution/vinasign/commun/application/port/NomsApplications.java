package ca.vinaitsolution.vinasign.commun.application.port;

import java.util.Map;

/**
 * Noms affichés des applications clientes de l'organisation courante, par identifiant de client (VS-165). Lecture entre
 * contextes : le nom seulement, jamais l'application elle-même ; une application révoquée garde son nom, puisque son
 * usage passé reste à expliquer.
 */
public interface NomsApplications {

    Map<String, String> deLOrganisationCourante();
}
