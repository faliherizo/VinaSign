package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.nio.file.Path;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Hiérarchie d'AC Vina (VS-170) : profils de certificat et AC en ligne, tous par la configuration. La racine hors ligne
 * n'est jamais déclarée ici : sa clé n'est ouverte qu'en cérémonie (VS-154).
 *
 * <p>Classe immuable plutôt qu'enregistrement : PIT ne sait pas remplacer à chaud, deux fois dans le même processus, un
 * enregistrement porteur de logique (attribut Record), et ses mutants finissaient en erreur d'exécution.
 */
@Validated
@ConfigurationProperties("vinasign.confiance.autorite")
public final class AutoriteProprietes {

    private final Path modulePkcs11;
    private final String pin;
    private final Map<String, @Valid AcEnLigne> autorites;
    private final Map<String, @Valid ProfilConfigure> profils;

    /**
     * @param modulePkcs11 fichier de configuration SunPKCS11 ; requis dès qu'une AC est déclarée
     * @param pin          PIN de l'utilisateur du jeton
     * @param autorites    AC en ligne, par code
     * @param profils      profils de certificat, par code
     */
    public AutoriteProprietes(Path modulePkcs11, String pin, Map<String, AcEnLigne> autorites,
                              Map<String, ProfilConfigure> profils) {
        this.autorites = autorites == null ? Map.of() : Map.copyOf(autorites);
        this.profils = profils == null ? Map.of() : Map.copyOf(profils);
        if (!this.autorites.isEmpty() && (modulePkcs11 == null || pin == null || pin.isBlank())) {
            throw new IllegalArgumentException("Une AC en ligne exige le module PKCS#11 et son PIN.");
        }
        this.modulePkcs11 = modulePkcs11;
        this.pin = pin;
    }

    public Path modulePkcs11() {
        return modulePkcs11;
    }

    public String pin() {
        return pin;
    }

    public Map<String, AcEnLigne> autorites() {
        return autorites;
    }

    public Map<String, ProfilConfigure> profils() {
        return profils;
    }

    /** Sans le PIN : rien de secret dans une trace ou un rapport d'erreur de liaison. */
    @Override
    public String toString() {
        return "AutoriteProprietes[autorites=" + autorites.keySet() + ", profils=" + profils.keySet() + "]";
    }
}
