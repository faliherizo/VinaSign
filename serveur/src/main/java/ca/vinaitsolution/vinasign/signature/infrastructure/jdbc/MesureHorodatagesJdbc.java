package ca.vinaitsolution.vinasign.signature.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.MesureHorodatages;
import java.time.YearMonth;
import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Usage d'horodatage dans PostgreSQL, sous la RLS de l'organisation (VS-165). La réservation est une mise à jour
 * conditionnelle : la base sérialise les demandes simultanées d'une même organisation sur sa ligne du mois.
 */
@Component
class MesureHorodatagesJdbc implements MesureHorodatages {

    private final JdbcClient jdbc;

    MesureHorodatagesJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean reserver(IdentifiantOrganisation organisation, YearMonth mois, OptionalLong quota) {
        jdbc.sql("INSERT INTO horodatage_mesure (tenant_id, mois, compte) VALUES (:org, :mois, 0) ON CONFLICT (tenant_id, mois) DO NOTHING")
                .param("org", organisation.valeur()).param("mois", mois.toString()).update();
        return jdbc.sql("""
                UPDATE horodatage_mesure SET compte = compte + 1
                WHERE tenant_id = :org AND mois = :mois AND (CAST(:quota AS BIGINT) IS NULL OR compte < CAST(:quota AS BIGINT))""")
                .param("org", organisation.valeur()).param("mois", mois.toString())
                .param("quota", quota.isPresent() ? quota.getAsLong() : null).update() == 1;
    }

    @Override
    public void liberer(IdentifiantOrganisation organisation, YearMonth mois) {
        jdbc.sql("UPDATE horodatage_mesure SET compte = compte - 1 WHERE tenant_id = :org AND mois = :mois AND compte > 0")
                .param("org", organisation.valeur()).param("mois", mois.toString()).update();
    }

    @Override
    public long compte(IdentifiantOrganisation organisation, YearMonth mois) {
        return jdbc.sql("SELECT COALESCE(SUM(compte), 0) FROM horodatage_mesure WHERE tenant_id = :org AND mois = :mois")
                .param("org", organisation.valeur()).param("mois", mois.toString()).query(Long.class).single();
    }
}
