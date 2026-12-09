package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import java.security.PublicKey;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.Autorites;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.FabriqueCertificats;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.JournalDesEmissions;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.RegistreCertificats;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;

/**
 * Émet un certificat selon un profil de la configuration, par une AC de ce service (VS-170). Le domaine décide de la
 * validité et des contraintes ; la fabrique signe ; le registre l'inscrit (statut OCSP, VS-180) ; le journal consigne. Le
 * certificat n'est rendu qu'une fois inscrit et consigné : un certificat sans trace ni statut ne doit pas exister. La
 * racine auto-signée n'est pas inscrite : aucune AC en ligne ne répond de son statut.
 */
public class EmettreCertificat {

    private final Map<String, ProfilCertificat> profils;
    private final Autorites autorites;
    private final FabriqueCertificats fabrique;
    private final RegistreCertificats registre;
    private final JournalDesEmissions journal;
    private final NumerosDeSerie numeros;
    private final Clock horloge;

    public EmettreCertificat(Map<String, ProfilCertificat> profils, Autorites autorites, FabriqueCertificats fabrique,
                             Collaborateurs collaborateurs) {
        this.profils = Map.copyOf(profils);
        this.autorites = autorites;
        this.fabrique = fabrique;
        this.registre = collaborateurs.registre();
        this.journal = collaborateurs.journal();
        this.numeros = collaborateurs.numeros();
        this.horloge = collaborateurs.horloge();
    }

    /** Registre, journal, numéros de série et horloge : les dépendances techniques de toute émission. */
    public record Collaborateurs(RegistreCertificats registre, JournalDesEmissions journal, NumerosDeSerie numeros,
                                 Clock horloge) {
        public Collaborateurs {
            Objects.requireNonNull(registre, "registre");
            Objects.requireNonNull(journal, "journal");
            Objects.requireNonNull(numeros, "numéros");
            Objects.requireNonNull(horloge, "horloge");
        }
    }

    public record Demande(String autorite, String profil, String sujet, PublicKey cle) {
        public Demande {
            Objects.requireNonNull(cle, "clé publique du sujet");
        }
    }

    public byte[] emettre(Demande demande) {
        ProfilCertificat profil = profil(demande.profil());
        AutoriteEmettrice emettrice = autorites.trouver(demande.autorite())
                .orElseThrow(() -> new Inconnu("AC", demande.autorite()));
        Emission emission = emettrice.planifier(profil, demande.sujet(), numeros.suivant(), horloge.instant());
        byte[] certificat = fabrique.emettre(demande.autorite(), emission, demande.cle());
        registre.inscrire(demande.autorite(), emission);
        journal.emis(demande.autorite(), emission);
        return certificat;
    }

    /** Racine auto-signée : réservée à la cérémonie (VS-154), qui charge la clé de la racine hors ligne. */
    public byte[] autoSigner(String autorite, String codeProfil, String sujet, PublicKey cle) {
        Emission emission = AutoriteEmettrice.racine(profil(codeProfil), sujet, numeros.suivant(), horloge.instant());
        byte[] certificat = fabrique.autoSigner(autorite, emission, Objects.requireNonNull(cle, "clé publique de la racine"));
        journal.emis(autorite, emission);
        return certificat;
    }

    private ProfilCertificat profil(String code) {
        ProfilCertificat profil = profils.get(code);
        if (profil == null) {
            throw new Inconnu("profil", code);
        }
        return profil;
    }

    public static final class Inconnu extends IllegalArgumentException {
        Inconnu(String nature, String code) {
            super(nature + " inconnu(e) : " + code + ".");
        }
    }
}
