package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Ce que le domaine sait d'une AC émettrice : son nom, sa période de validité, sa contrainte de longueur de chemin.
 * Elle décide si un profil peut être émis maintenant (RFC 5280 § 4.2.1.9 et § 6.1.4).
 */
public record AutoriteEmettrice(String nom, Instant debut, Instant fin, boolean autorite, OptionalInt longueurChemin) {

    public AutoriteEmettrice {
        Objects.requireNonNull(nom, "nom");
        Objects.requireNonNull(debut, "début");
        Objects.requireNonNull(fin, "fin");
        Objects.requireNonNull(longueurChemin, "longueur de chemin");
    }

    /**
     * Prépare l'émission : la validité commence maintenant et ne dépasse jamais celle de l'AC (un certificat qui survit à
     * son émettrice serait invalide avant son échéance). Refusée si l'émettrice n'est pas une AC en cours de validité, ou
     * si sa contrainte de chemin interdit l'AC demandée.
     */
    public Emission planifier(ProfilCertificat profil, String sujet, BigInteger numero, Instant maintenant) {
        if (!autorite) {
            throw new EmissionRefusee("l'émetteur n'est pas une AC");
        }
        if (maintenant.isBefore(debut) || maintenant.isAfter(fin)) {
            throw new EmissionRefusee("l'AC émettrice n'est pas en cours de validité");
        }
        if (profil.autorite() && !cheminPermis(profil)) {
            throw new EmissionRefusee("la longueur de chemin de l'AC émettrice interdit cette AC subordonnée");
        }
        Instant finDemandee = maintenant.plus(profil.validite());
        if (finDemandee.isAfter(fin)) {
            throw new EmissionRefusee("la validité demandée dépasse celle de l'AC émettrice");
        }
        return new Emission(profil, sujet, numero, maintenant, finDemandee);
    }

    private boolean cheminPermis(ProfilCertificat profil) {
        if (longueurChemin.isEmpty()) {
            return true;
        }
        // Une sous-AC doit déclarer une longueur strictement inférieure à celle de l'émettrice : avec 0, aucune n'est permise.
        return profil.longueurChemin().isPresent() && profil.longueurChemin().getAsInt() < longueurChemin.getAsInt();
    }

    /** Racine auto-signée (cérémonie, VS-154) : seule une AC peut l'être. */
    public static Emission racine(ProfilCertificat profil, String sujet, BigInteger numero, Instant maintenant) {
        if (!profil.autorite()) {
            throw new EmissionRefusee("une racine est une AC");
        }
        return new Emission(profil, sujet, numero, maintenant, maintenant.plus(profil.validite()));
    }

    public static final class EmissionRefusee extends IllegalStateException {
        EmissionRefusee(String motif) {
            super("Émission refusée : " + motif + ".");
        }
    }
}
