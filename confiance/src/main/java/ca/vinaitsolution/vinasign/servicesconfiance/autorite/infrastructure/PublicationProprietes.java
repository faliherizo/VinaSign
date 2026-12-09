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

    /**
     * @param adresse     base publique, ex. {@code http://pki.vinaitsolution.ca} ; absente, les certificats émis ne
     *                    portent ni AIA ni CDP
     * @param certificats certificats d'AC publiés sans que l'AC soit en ligne, par code (fichier PEM)
     * @param politiques  documents de politique, par code (fichier PDF)
     */
    public PublicationProprietes(URI adresse, Map<String, Path> certificats, Map<String, Path> politiques) {
        this.points = Optional.ofNullable(adresse).map(AdressePublication::new).map(PointsDePublication::new);
        this.certificats = certificats == null ? Map.of() : Map.copyOf(certificats);
        this.politiques = politiques == null ? Map.of() : Map.copyOf(politiques);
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
