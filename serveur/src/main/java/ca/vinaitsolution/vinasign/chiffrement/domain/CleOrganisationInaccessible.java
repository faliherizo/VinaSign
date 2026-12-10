package ca.vinaitsolution.vinasign.chiffrement.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/** La clé proposée par l'organisation n'a pas passé l'essai (envelopper puis déballer) : elle n'est pas retenue (VS-133). */
public class CleOrganisationInaccessible extends ErreurMetier {

    public CleOrganisationInaccessible(String motif) {
        super(Nature.INVALIDE, "cle-organisation-inaccessible", motif);
    }
}
