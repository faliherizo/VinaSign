package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Répondeur OCSP (VS-180) : fenêtre de validité, bornes des demandes et délégués par AC (code de l'AC au registre).
 * Classe immuable plutôt qu'enregistrement : PIT ne remplace pas à chaud un enregistrement porteur de logique.
 */
@Validated
@ConfigurationProperties("vinasign.confiance.statut")
public final class StatutProprietes {

    private final Duration validite;
    private final int interrogationsMaximales;
    private final int tailleMaximaleDemande;
    private final Path modulePkcs11;
    private final String pin;
    private final Map<String, @Valid RepondeurConfigure> repondeurs;

    /**
     * @param validite                écart entre thisUpdate et nextUpdate
     * @param interrogationsMaximales questions acceptées par demande
     * @param tailleMaximaleDemande   taille maximale d'une demande, en octets
     * @param modulePkcs11            fichier de configuration SunPKCS11 ; requis dès qu'un délégué est déclaré
     * @param pin                     PIN de l'utilisateur du jeton
     * @param repondeurs              délégués, par code d'AC
     */
    public StatutProprietes(Duration validite, int interrogationsMaximales, int tailleMaximaleDemande, Path modulePkcs11,
                            String pin, Map<String, RepondeurConfigure> repondeurs) {
        this.repondeurs = repondeurs == null ? Map.of() : Map.copyOf(repondeurs);
        if (!this.repondeurs.isEmpty() && (modulePkcs11 == null || pin == null || pin.isBlank())) {
            throw new IllegalArgumentException("Un délégué OCSP exige le module PKCS#11 et son PIN.");
        }
        if (tailleMaximaleDemande < 1 || tailleMaximaleDemande > 65536) {
            throw new IllegalArgumentException("Taille maximale d'une demande OCSP : de 1 à 65 536 octets.");
        }
        this.validite = validite;
        this.interrogationsMaximales = interrogationsMaximales;
        this.tailleMaximaleDemande = tailleMaximaleDemande;
        this.modulePkcs11 = modulePkcs11;
        this.pin = pin;
    }

    public Duration validite() {
        return validite;
    }

    public int interrogationsMaximales() {
        return interrogationsMaximales;
    }

    public int tailleMaximaleDemande() {
        return tailleMaximaleDemande;
    }

    public Path modulePkcs11() {
        return modulePkcs11;
    }

    public String pin() {
        return pin;
    }

    public Map<String, RepondeurConfigure> repondeurs() {
        return repondeurs;
    }

    /** Sans le PIN : rien de secret dans une trace ou un rapport d'erreur de liaison. */
    @Override
    public String toString() {
        return "StatutProprietes[validite=" + validite + ", repondeurs=" + repondeurs.keySet() + "]";
    }
}
