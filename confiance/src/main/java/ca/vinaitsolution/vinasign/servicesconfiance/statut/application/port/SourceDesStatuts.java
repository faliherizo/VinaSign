package ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port;

import java.math.BigInteger;

import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

/** Statut d'un certificat d'une AC de ce service ; « inconnu » pour un numéro jamais émis. */
public interface SourceDesStatuts {

    Statut statut(String autorite, BigInteger numero);
}
