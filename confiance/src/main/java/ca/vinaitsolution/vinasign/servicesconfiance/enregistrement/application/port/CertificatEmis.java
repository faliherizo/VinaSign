package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

import java.util.Objects;

/** Certificat délivré pour une demande approuvée : numéro de série (hexadécimal) et DER. */
public record CertificatEmis(String numero, byte[] der) {

    public CertificatEmis {
        Objects.requireNonNull(numero, "numéro de série");
        der = Objects.requireNonNull(der, "certificat").clone();
    }

    @Override
    public byte[] der() {
        return der.clone();
    }
}
