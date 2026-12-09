package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.Habilitations;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.NaturesOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.Decideur;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.NatureOperation;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Natures d'opération et habilitations lues en base à chaque décision : une habilitation retirée ou une nature
 * désactivée vaut aussitôt, sans redéploiement. Un rôle désactivé au référentiel n'habilite plus personne.
 */
public class ReferentielsControleJdbc implements NaturesOperation, Habilitations {

    private final JdbcClient jdbc;

    public ReferentielsControleJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<NatureOperation> active(String code) {
        return jdbc.sql("select code, role_requis, personnes, delai from nature_operation_sensible where code = :code and actif")
                .param("code", code)
                .query((r, ligne) -> new NatureOperation(r.getString("code"), r.getString("role_requis"), r.getInt("personnes"),
                        Duration.parse(r.getString("delai")))).optional();
    }

    @Override
    public Set<String> roles(Decideur decideur) {
        return new HashSet<>(jdbc.sql("select h.role from habilitation_operateur h join role_operateur_confiance r on r.code = h.role "
                        + "where h.operateur = :operateur and r.actif")
                .param("operateur", decideur.identifiant()).query(String.class).list());
    }
}
