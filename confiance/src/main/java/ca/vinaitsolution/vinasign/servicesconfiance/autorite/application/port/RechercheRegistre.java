package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.FicheCertificat;
import java.math.BigInteger;
import java.util.List;

/** Recherche au registre des certificats émis par numéro de série, toutes AC confondues. */
public interface RechercheRegistre {

    List<FicheCertificat> parNumero(BigInteger numero);
}
