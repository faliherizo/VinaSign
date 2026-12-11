package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.Titulaires;
import java.math.BigInteger;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Titulaire d'un certificat pour le contexte autorite : le sujet de la demande approuvée qui l'a produit, lu dans la
 * table de l'autorité d'enregistrement, qui en reste seule propriétaire. Numéro en hexadécimal minuscule, comme au
 * registre et à la délivrance.
 */
public class TitulairesDesDemandes implements Titulaires {

    private final JdbcClient jdbc;

    public TitulairesDesDemandes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> titulaire(String autorite, BigInteger numero) {
        return jdbc.sql("select sujet from demande_certificat where autorite = :autorite and numero_certificat = :numero "
                        + "order by decidee_le limit 1")
                .param("autorite", autorite)
                .param("numero", numero.toString(16))
                .query(String.class).optional();
    }
}
