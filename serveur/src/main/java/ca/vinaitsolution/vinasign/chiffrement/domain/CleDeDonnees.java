package ca.vinaitsolution.vinasign.chiffrement.domain;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.time.Instant;

/**
 * Clé de données d'une organisation, dans sa seule forme enveloppée (VS-133, VS-ADR-014) : la clé en clair n'existe
 * qu'en mémoire, le temps de la déballer. La version la plus haute chiffre les objets nouveaux ; les autres ne servent
 * plus qu'à relire.
 *
 * @param coffre code du référentiel {@code coffre-cles}
 * @param uriCle clé de l'organisation dans ce coffre (KEK)
 */
public record CleDeDonnees(IdentifiantOrganisation organisation, int version, String coffre, String uriCle, byte[] enveloppee, Instant creeeLe) {

    public CleDeDonnees {
        if (organisation == null || version < 1 || coffre == null || coffre.isBlank() || uriCle == null || uriCle.isBlank() || enveloppee == null
                || enveloppee.length == 0 || creeeLe == null) {
            throw new IllegalArgumentException("Clé de données incomplète.");
        }
        enveloppee = enveloppee.clone();
    }

    @Override
    public byte[] enveloppee() {
        return enveloppee.clone();
    }

    /** Même clé de données, enveloppée par une autre clé de l'organisation (rotation : les objets ne changent pas). */
    public CleDeDonnees reenvelopper(String autreCoffre, String autreUri, byte[] autreEnveloppe) {
        return new CleDeDonnees(organisation, version, autreCoffre, autreUri, autreEnveloppe, creeeLe);
    }

    /** La forme enveloppée n'apparaît jamais dans une trace. */
    @Override
    public String toString() {
        return "CleDeDonnees[organisation=" + organisation + ", version=" + version + ", coffre=" + coffre + "]";
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CleDeDonnees c && organisation.equals(c.organisation) && version == c.version;
    }

    @Override
    public int hashCode() {
        return organisation.hashCode() * 31 + version;
    }
}
