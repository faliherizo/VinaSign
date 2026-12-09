package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc;

import java.security.cert.X509Certificate;
import java.util.Objects;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AdressePublication;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;

/**
 * AC dont la clé est ouverte dans le module. Le certificat est absent pour une racine en cours de cérémonie, qui n'a
 * encore rien signé. Les adresses de publication (VS-175) sont portées par les certificats que l'AC émet.
 *
 * @param condensat            SHA-256, SHA-384 ou SHA-512 ; SHA-384 pour une clé P-384
 * @param crl                  point de distribution de la CRL de cette AC (cRLDistributionPoints)
 * @param certificatEmettrice  adresse du certificat de cette AC (authorityInfoAccess caIssuers)
 */
public record AutoriteChargee(ClePkcs11 cle, Optional<X509Certificate> certificat, String condensat,
                              Optional<AdressePublication> crl, Optional<AdressePublication> certificatEmettrice) {

    public AutoriteChargee {
        Objects.requireNonNull(cle, "clé");
        Objects.requireNonNull(certificat, "certificat");
        Objects.requireNonNull(condensat, "condensat");
        Objects.requireNonNull(crl, "crl");
        Objects.requireNonNull(certificatEmettrice, "certificat de l'émettrice");
    }
}
