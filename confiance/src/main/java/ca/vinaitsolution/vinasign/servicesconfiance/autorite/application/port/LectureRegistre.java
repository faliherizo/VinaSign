package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.math.BigInteger;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EtatCertificat;

/** Lecture du registre des certificats émis, par AC et numéro de série. */
public interface LectureRegistre {

    Optional<EtatCertificat> etat(String autorite, BigInteger numero);
}
