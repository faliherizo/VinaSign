package ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.confiance.application.port.AnnuaireOperateurs;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Annuaire des opérateurs de la plateforme (table {@code operateur_plateforme}, sans organisation). */
public class AnnuaireOperateursJdbc implements AnnuaireOperateurs {

    private static final int NOM_MAX = 200;

    private final JdbcClient jdbc;
    private final Clock horloge;

    public AnnuaireOperateursJdbc(JdbcClient jdbc, Clock horloge) {
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    @Override
    public void retenir(String identifiant, String nom) {
        jdbc.sql("""
                INSERT INTO operateur_plateforme (identifiant, nom, vu_le) VALUES (:id, :nom, :le)
                ON CONFLICT (identifiant) DO UPDATE SET nom = EXCLUDED.nom, vu_le = EXCLUDED.vu_le""")
                .param("id", identifiant).param("nom", nom.length() > NOM_MAX ? nom.substring(0, NOM_MAX) : nom)
                .param("le", Timestamp.from(horloge.instant())).update();
    }

    @Override
    public Map<String, String> noms(Collection<String> identifiants) {
        if (identifiants.isEmpty()) {
            return Map.of();
        }
        Map<String, String> noms = new HashMap<>();
        jdbc.sql("SELECT identifiant, nom FROM operateur_plateforme WHERE identifiant IN (:ids)")
                .param("ids", List.copyOf(identifiants)).query(rs -> {
                    noms.put(rs.getString("identifiant"), rs.getString("nom"));
                });
        return Map.copyOf(noms);
    }
}
