package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Certificat d'une AC Vina tel qu'il est publié (VS-175) : DER, sujet et fin de validité. L'empreinte SHA-256 du DER
 * est celle qu'un client compare avant d'installer la racine (stratégie de groupe, réglages Adobe).
 */
public record CertificatAc(String code, byte[] der, String sujet, Instant fin) {

    public CertificatAc {
        PointsDePublication.exigerCode(code);
        Objects.requireNonNull(sujet, "sujet");
        Objects.requireNonNull(fin, "fin de validité");
        if (der == null || der.length == 0) {
            throw new IllegalArgumentException("Certificat publié vide.");
        }
        der = der.clone();
    }

    @Override
    public byte[] der() {
        return der.clone();
    }

    /** SHA-256 du DER, en hexadécimal minuscule. */
    public String empreinte() {
        return HexFormat.of().formatHex(condenseur("SHA-256").digest(der));
    }

    /** SHA-256 est exigé de toute JVM conforme ; son absence est une erreur d'environnement, pas un cas métier. */
    static MessageDigest condenseur(String algorithme) {
        try {
            return MessageDigest.getInstance(algorithme);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(algorithme + " indisponible", e);
        }
    }
}
