package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.security.PublicKey;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;

/**
 * Encode et signe un certificat décidé par le domaine, avec la clé de l'AC désignée (module PKCS#11). L'adaptateur
 * ajoute ce qui tient à l'émettrice : identifiants de clé, adresses de publication de la CRL et du certificat.
 */
public interface FabriqueCertificats {

    /** @return le certificat encodé en DER */
    byte[] emettre(String autorite, Emission emission, PublicKey cleSujet);

    /** Certificat auto-signé de la racine, à la cérémonie : la clé de la racine signe sa propre clé publique. */
    byte[] autoSigner(String autorite, Emission emission, PublicKey cle);
}
