package ca.vinaitsolution.vinasign.chiffrement.application.port;

import ca.vinaitsolution.vinasign.chiffrement.domain.CleDeDonnees;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.util.List;
import java.util.Optional;

/** Clés de données enveloppées, sous la RLS de l'organisation. */
public interface ClesDeDonnees {

    /** Version la plus haute : celle qui chiffre les objets nouveaux. */
    Optional<CleDeDonnees> active(IdentifiantOrganisation organisation);

    Optional<CleDeDonnees> version(IdentifiantOrganisation organisation, int version);

    List<CleDeDonnees> toutes(IdentifiantOrganisation organisation);

    /** {@code CleOrganisationInaccessible} si une autre configuration a pris cette version entre-temps. */
    void ajouter(CleDeDonnees cle);

    /** Remplace l'enveloppe d'une version existante (rotation de la clé de l'organisation). */
    void reenvelopper(CleDeDonnees cle);
}
