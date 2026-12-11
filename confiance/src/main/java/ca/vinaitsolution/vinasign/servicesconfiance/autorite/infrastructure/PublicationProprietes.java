package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.net.URI;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.context.properties.ConfigurationProperties;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AdressePublication;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PointsDePublication;

/**
 * Publication des ancres Vina (VS-175) : adresse publique dont dérivent AIA et CDP, certificats d'AC publiés en plus
 * des AC en ligne (la racine hors ligne), documents de politique en PDF.
 *
 * <p>Classe immuable plutôt qu'enregistrement, pour la même raison qu'{@link AutoriteProprietes}.
 */
@ConfigurationProperties("vinasign.confiance.publication")
public final class PublicationProprietes {

    private final Optional<PointsDePublication> points;
    private final Map<String, Path> certificats;
    private final Map<String, Path> politiques;
    private final Map<String, String> emplacements;

    /** Emplacement affiché d'une AC publiée seulement, quand la configuration n'en déclare pas. */
    public static final String HORS_LIGNE = "Hors ligne";

    /**
     * @param adresse     base publique, ex. {@code http://pki.vinaitsolution.ca} ; absente, les certificats émis ne
     *                    portent ni AIA ni CDP
     * @param certificats certificats d'AC publiés sans que l'AC soit en ligne, par code (fichier PEM)
     * @param politiques  documents de politique, par code (fichier PDF)
     * @param emplacements libellé de l'emplacement de la clé de chaque AC publiée seulement (ex. « Hors ligne (coffre) »),
     *                     affiché par la supervision ; jamais la clé ni un secret
     */
    public PublicationProprietes(URI adresse, Map<String, Path> certificats, Map<String, Path> politiques,
                                 Map<String, String> emplacements) {
        this.points = Optional.ofNullable(adresse).map(AdressePublication::new).map(PointsDePublication::new);
        this.certificats = certificats == null ? Map.of() : Map.copyOf(certificats);
        this.politiques = politiques == null ? Map.of() : Map.copyOf(politiques);
        this.emplacements = emplacements == null ? Map.of() : Map.copyOf(emplacements);
    }

    /** Emplacement déclaré de la clé d'une AC publiée seulement, sinon {@value #HORS_LIGNE}. */
    public String emplacement(String code) {
        return emplacements.getOrDefault(code, HORS_LIGNE);
    }

    public Optional<PointsDePublication> points() {
        return points;
    }

    public Map<String, Path> politiques() {
        return politiques;
    }

    /**
     * Fichiers des certificats publiés : ceux des AC en ligne, puis les autres.
     *
     * @throws IllegalStateException si un code est déclaré des deux côtés : deux certificats pour une même adresse
     */
    public Map<String, Path> fichiersCertificats(Map<String, AcEnLigne> enLigne) {
        Map<String, Path> fichiers = new HashMap<>();
        enLigne.forEach((code, ac) -> fichiers.put(code, ac.certificat()));
        certificats.forEach((code, fichier) -> {
            if (fichiers.putIfAbsent(code, fichier) != null) {
                throw new IllegalStateException("Certificat publié deux fois sous le code « " + code + " ».");
            }
        });
        return Map.copyOf(fichiers);
    }
}
