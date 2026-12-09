package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.util.Map;
import java.util.Optional;

/**
 * Condensé de la famille SHA-2 et sa longueur. Seuls ces trois-là sont connus du domaine : SHA-1 et tout autre condensé
 * sont refusés quelle que soit la configuration. Il s'agit d'identifiants normalisés (NIST, RFC 5754), non d'une liste
 * métier ; la configuration choisit parmi eux.
 */
public record AlgorithmeCondensat(String oid, int longueur) {

    private static final Map<String, AlgorithmeCondensat> SHA2 = Map.of(
            "2.16.840.1.101.3.4.2.1", new AlgorithmeCondensat("2.16.840.1.101.3.4.2.1", 32),
            "2.16.840.1.101.3.4.2.2", new AlgorithmeCondensat("2.16.840.1.101.3.4.2.2", 48),
            "2.16.840.1.101.3.4.2.3", new AlgorithmeCondensat("2.16.840.1.101.3.4.2.3", 64));

    public static Optional<AlgorithmeCondensat> sha2(String oid) {
        return Optional.ofNullable(SHA2.get(oid));
    }
}
