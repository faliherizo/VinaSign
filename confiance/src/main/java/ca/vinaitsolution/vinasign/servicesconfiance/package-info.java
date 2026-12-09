/**
 * Services de confiance de VinaSign (VS-ADR-010) : horodatage, autorité de certification, statut des certificats.
 * Déployable séparé de la plateforme, avec son schéma de base et son réseau. Deux connecteurs :
 * <ul>
 *   <li>interne, en mTLS : la plateforme seulement, identifiée par son certificat client ;</li>
 *   <li>public, en HTTP : les seules routes annotées {@link ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.RoutePublique},
 *   chacune motivée dans securite/donnees/surface-publique.json.</li>
 * </ul>
 * Découpage par contexte : {@code <contexte>.{domain,application,infrastructure}}, comme le serveur.
 */
package ca.vinaitsolution.vinasign.servicesconfiance;
