package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.RechercheRegistre;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.Titulaires;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.FicheCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.NumeroSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.StatutRegistre;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Retrouve un certificat par le numéro de série saisi (console, révocation VS-174) : chaque AC qui l'a émis, son statut
 * à cet instant et, s'il est connu, son titulaire.
 */
public class RechercherCertificat {

    /** Certificat trouvé, son statut et son titulaire s'il vient d'une demande d'enregistrement. */
    public record Trouve(FicheCertificat fiche, StatutRegistre statut, Optional<String> titulaire) {
        public Trouve {
            Objects.requireNonNull(fiche, "fiche");
            Objects.requireNonNull(statut, "statut");
            Objects.requireNonNull(titulaire, "titulaire");
        }
    }

    private final RechercheRegistre registre;
    private final Titulaires titulaires;
    private final Clock horloge;

    public RechercherCertificat(RechercheRegistre registre, Titulaires titulaires, Clock horloge) {
        this.registre = registre;
        this.titulaires = titulaires;
        this.horloge = horloge;
    }

    /**
     * @throws IllegalArgumentException si le numéro n'est pas un numéro de série admissible
     * @throws CertificatIntrouvable    si aucune AC ne l'a émis
     */
    public List<Trouve> rechercher(String numero) {
        List<FicheCertificat> fiches = registre.parNumero(NumeroSerie.lire(numero));
        if (fiches.isEmpty()) {
            throw new CertificatIntrouvable();
        }
        var maintenant = horloge.instant();
        return fiches.stream()
                .map(f -> new Trouve(f, f.statut(maintenant), titulaires.titulaire(f.autorite(), f.numero())))
                .toList();
    }
}
