package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import java.math.BigInteger;
import java.security.SecureRandom;

/**
 * 127 bits aléatoires, bit de poids fort fixé (longueur constante, entier positif) : uniques entre instances et sites
 * sans coordination, collision de probabilité négligeable (spike VS-150, § 4). Jetons (VS-160) et certificats (VS-170).
 */
public class NumerosDeSerieAleatoires implements NumerosDeSerie {

    private final SecureRandom alea;

    public NumerosDeSerieAleatoires(SecureRandom alea) {
        this.alea = alea;
    }

    @Override
    public BigInteger suivant() {
        return new BigInteger(127, alea).setBit(126);
    }
}
