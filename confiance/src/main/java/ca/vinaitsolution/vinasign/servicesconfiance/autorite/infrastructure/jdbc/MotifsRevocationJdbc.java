package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.MotifsRevocation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.MotifRevocation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueRevocation;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Motifs de révocation de la table {@code motif_revocation_certificat} : un motif ajouté en base sert sans redéploiement. */
public class MotifsRevocationJdbc implements MotifsRevocation {

    private final JdbcClient jdbc;

    public MotifsRevocationJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<MotifRevocation> actif(String code) {
        return jdbc.sql("select code, code_crl, exige_date_compromission from motif_revocation_certificat where code = :code and actif")
                .param("code", code)
                .query((r, ligne) -> new MotifRevocation(r.getString("code"), r.getInt("code_crl"), r.getBoolean("exige_date_compromission")))
                .optional();
    }

    @Override
    public MotifRevocation suspension() {
        return jdbc.sql("select code, code_crl from motif_revocation_certificat where code_crl = :suspension")
                .param("suspension", PolitiqueRevocation.SUSPENSION)
                .query((r, ligne) -> new MotifRevocation(r.getString("code"), r.getInt("code_crl"))).single();
    }
}
