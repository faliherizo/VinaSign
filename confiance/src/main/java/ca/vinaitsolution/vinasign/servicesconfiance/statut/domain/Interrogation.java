package ca.vinaitsolution.vinasign.servicesconfiance.statut.domain;

import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;

/**
 * Une question d'une demande OCSP : le numéro de série, et l'AC de ce service à laquelle l'émetteur désigné correspond
 * (empreintes du nom et de la clé) ; absente si l'émetteur n'est pas servi ici.
 */
public record Interrogation(Optional<String> autorite, BigInteger numero) {

    public Interrogation {
        Objects.requireNonNull(autorite, "autorité");
        Objects.requireNonNull(numero, "numéro de série");
    }
}
