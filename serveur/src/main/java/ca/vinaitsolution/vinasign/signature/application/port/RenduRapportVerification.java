package ca.vinaitsolution.vinasign.signature.application.port;

import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport;

/** Mise en page du rapport de vérification (VS-191) : le contenu est déjà rédigé et libellé, le rendu ne décide de rien. */
public interface RenduRapportVerification {

    /** @return le rapport en PDF, produit en mémoire : rien n'est écrit sur disque */
    byte[] rendre(DocumentRapport document);
}
