package ca.vinaitsolution.vinasign.commun.application.port;

import java.util.Set;
import java.util.UUID;

/**
 * Adresse de l'interface du signataire pour une organisation (VS-123) : son sous-domaine de marque si elle en a un et que
 * la plateforme sert les sous-domaines, sinon l'adresse commune. Lecture entre contextes, sous la RLS de l'organisation.
 */
public interface AdressesSignataire {

    /** Adresse sans barre oblique finale, à laquelle s'ajoutent les chemins du signataire ({@code /s/…}, {@code /integre/…}). */
    String de(UUID organisation);

    /** Origines d'où le signataire de cette organisation peut agir : l'adresse commune, et son sous-domaine s'il en a un. */
    Set<String> origines(UUID organisation);
}
