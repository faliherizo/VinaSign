package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import java.math.BigInteger;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.LectureRegistre;

/** Point d'entrée en lecture du registre pour les autres contextes (statut des certificats). */
public class ConsulterCertificat {

    private final LectureRegistre registre;

    public ConsulterCertificat(LectureRegistre registre) {
        this.registre = registre;
    }

    public Optional<EtatCertificat> etat(String autorite, BigInteger numero) {
        if (numero.signum() <= 0) {
            return Optional.empty();
        }
        return registre.etat(autorite, numero);
    }
}
