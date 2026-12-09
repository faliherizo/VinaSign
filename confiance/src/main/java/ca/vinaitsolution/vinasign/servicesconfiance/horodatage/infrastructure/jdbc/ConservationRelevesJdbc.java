package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ConservationReleves;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Relevés en table {@code confiance.releve_horloge}, en ajout seulement (changeset 007) ; durées en nanosecondes. */
public class ConservationRelevesJdbc implements ConservationReleves {

    private final JdbcClient jdbc;

    public ConservationRelevesJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void conserver(ReleveSynchronisation releve) {
        jdbc.sql("""
                        insert into releve_horloge (le, synchronisee, decalage_ns, dispersion_racine_ns, delai_racine_ns,
                                                    sources_authentifiees)
                        values (:le, :synchronisee, :decalage, :dispersion, :delai, :sources)""")
                .param("le", OffsetDateTime.ofInstant(releve.le(), ZoneOffset.UTC))
                .param("synchronisee", releve.synchronisee())
                .param("decalage", releve.decalage().toNanos())
                .param("dispersion", releve.dispersionRacine().toNanos())
                .param("delai", releve.delaiRacine().toNanos())
                .param("sources", releve.sourcesAuthentifiees())
                .update();
    }
}
