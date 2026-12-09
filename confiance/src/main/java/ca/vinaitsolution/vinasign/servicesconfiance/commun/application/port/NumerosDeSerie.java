package ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port;

import java.math.BigInteger;

/** Numéros de série des jetons et des certificats : uniques entre instances et entre sites (VS-164), sans coordination. */
public interface NumerosDeSerie {
    BigInteger suivant();
}
