package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.math.BigInteger;
import java.util.Optional;

/**
 * Titulaire d'un certificat : le sujet de la demande d'enregistrement qui l'a produit (VS-172). Le registre n'en garde
 * aucun ; un certificat émis hors demande (AC, TSA, individuel éphémère) n'en a pas ici.
 */
public interface Titulaires {

    Optional<String> titulaire(String autorite, BigInteger numero);
}
