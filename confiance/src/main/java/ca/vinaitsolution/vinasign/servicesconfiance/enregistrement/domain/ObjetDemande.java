package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.util.Objects;

/**
 * Ce qui est demandé : l'AC émettrice, le profil, le sujet vérifié par la plateforme et la clé publique du sujet
 * (SubjectPublicKeyInfo DER), dont la possession a été prouvée au dépôt.
 */
public record ObjetDemande(String autorite, String profil, String sujet, byte[] cle) {

    public ObjetDemande {
        Objects.requireNonNull(autorite, "autorité");
        Objects.requireNonNull(profil, "profil");
        Objects.requireNonNull(sujet, "sujet");
        cle = Objects.requireNonNull(cle, "clé publique").clone();
    }

    @Override
    public byte[] cle() {
        return cle.clone();
    }
}
