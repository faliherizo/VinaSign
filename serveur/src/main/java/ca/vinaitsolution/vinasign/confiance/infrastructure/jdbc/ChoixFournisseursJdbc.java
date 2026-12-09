package ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.ChoixFournisseurs;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Choix des organisations dans PostgreSQL, sous la RLS de l'organisation (VS-157). */
@Component
class ChoixFournisseursJdbc implements ChoixFournisseurs {

    private final JdbcClient jdbc;

    ChoixFournisseursJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, String> de(IdentifiantOrganisation organisation) {
        Map<String, String> choix = new LinkedHashMap<>();
        jdbc.sql("SELECT juridiction, fournisseur FROM fournisseur_confiance_organisation WHERE tenant_id = :org ORDER BY juridiction")
                .param("org", organisation.valeur()).query(rs -> {
                    choix.put(rs.getString("juridiction"), rs.getString("fournisseur"));
                });
        return Map.copyOf(choix);
    }

    @Override
    public void enregistrer(IdentifiantOrganisation organisation, String juridiction, String fournisseur, Instant le) {
        jdbc.sql("""
                INSERT INTO fournisseur_confiance_organisation (tenant_id, juridiction, fournisseur, choisi_le)
                VALUES (:org, :juridiction, :fournisseur, :le)
                ON CONFLICT (tenant_id, juridiction) DO UPDATE SET fournisseur = EXCLUDED.fournisseur, choisi_le = EXCLUDED.choisi_le""")
                .param("org", organisation.valeur()).param("juridiction", juridiction).param("fournisseur", fournisseur)
                .param("le", Timestamp.from(le)).update();
    }
}
