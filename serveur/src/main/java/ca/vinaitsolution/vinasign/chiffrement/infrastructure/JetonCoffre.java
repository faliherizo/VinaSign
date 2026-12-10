package ca.vinaitsolution.vinasign.chiffrement.infrastructure;

/** Jeton porteur de la plateforme pour le coffre Azure de l'organisation (VS-133) : identité gérée en exploitation. */
@FunctionalInterface
public interface JetonCoffre {

    String jeton();
}
