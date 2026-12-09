package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.MotifsDeRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.MotifRefus;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Référentiel {@code confiance.motif_refus_enregistrement} : libellés par langue, ordre, activation. */
public class MotifsDeRefusJdbc implements MotifsDeRefus {

    private final JdbcClient jdbc;

    public MotifsDeRefusJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean actif(MotifRefus motif) {
        return jdbc.sql("select count(*) from motif_refus_enregistrement where code = :code and actif")
                .param("code", motif.code()).query(Long.class).single() == 1L;
    }

    @Override
    public List<Libelle> actifs() {
        return jdbc.sql("select code, libelle_fr, libelle_en, ordre from motif_refus_enregistrement where actif order by ordre, code")
                .query((r, ligne) -> new Libelle(r.getString("code"),
                        Map.of("fr", r.getString("libelle_fr"), "en", r.getString("libelle_en")), r.getInt("ordre")))
                .list();
    }
}
