package ca.vinaitsolution.vinasign.chiffrement.application.port;

/**
 * Coffre où l'organisation détient sa clé (KEK) : il enveloppe et déballe une clé de données sans jamais livrer la sienne
 * (VS-133). Un refus du coffre (clé révoquée, désactivée, retirée) lève {@code CleOrganisationRevoquee}.
 */
public interface CoffreDeCles {

    /** Code du référentiel {@code coffre-cles} servi par cet adaptateur. */
    String code();

    /** {@code IllegalArgumentException} si l'URI de la clé n'est pas admise par ce coffre. */
    void verifierUri(String uriCle);

    byte[] envelopper(String uriCle, byte[] cleDeDonnees);

    byte[] deballer(String uriCle, byte[] enveloppee);
}
