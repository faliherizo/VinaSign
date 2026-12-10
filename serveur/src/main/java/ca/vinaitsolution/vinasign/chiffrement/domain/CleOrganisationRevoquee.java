package ca.vinaitsolution.vinasign.chiffrement.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/**
 * Le coffre de l'organisation refuse de déballer sa clé de données (VS-133) : clé révoquée, désactivée ou retirée. Les
 * objets restent en place mais illisibles tant que l'organisation ne la rétablit pas.
 */
public class CleOrganisationRevoquee extends ErreurMetier {

    public CleOrganisationRevoquee() {
        super(Nature.VERROUILLE, "cle-organisation-revoquee",
                "La clé de l'organisation est révoquée ou inaccessible : ses documents restent illisibles tant qu'elle ne la rétablit pas.");
    }
}
