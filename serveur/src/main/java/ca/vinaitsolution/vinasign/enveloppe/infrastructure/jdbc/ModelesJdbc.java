package ca.vinaitsolution.vinasign.enveloppe.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.enveloppe.application.port.ModelesEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ChampModele;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleModifie;
import ca.vinaitsolution.vinasign.enveloppe.domain.RoleModele;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Modèles dans PostgreSQL, sous la RLS de l'organisation (VS-062) ; le rôle applicatif n'a ni UPDATE ni DELETE. */
@Component
class ModelesJdbc implements ModelesEnveloppe {

    private record Entete(UUID id, IdentifiantOrganisation organisation, int version, String nom, String mode, Timestamp creeLe) {
    }

    private final JdbcClient jdbc;

    ModelesJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void ajouter(ModeleEnveloppe m, String auteur) {
        try {
            jdbc.sql("""
                    INSERT INTO modele_enveloppe (id, version, tenant_id, nom, mode, cree_le, cree_par)
                    VALUES (:id, :version, :org, :nom, :mode, :le, :auteur)""")
                    .param("id", m.id()).param("version", m.version()).param("org", m.organisation().valeur()).param("nom", m.nom())
                    .param("mode", m.mode()).param("le", Timestamp.from(m.creeLe())).param("auteur", auteur).update();
        } catch (DuplicateKeyException e) {
            throw new ModeleModifie();
        }
        for (int rang = 0; rang < m.roles().size(); rang++) {
            RoleModele r = m.roles().get(rang);
            jdbc.sql("""
                    INSERT INTO modele_role (modele_id, version, tenant_id, code, rang, ordre, type, niveau)
                    VALUES (:id, :version, :org, :code, :rang, :ordre, :type, :niveau)""")
                    .param("id", m.id()).param("version", m.version()).param("org", m.organisation().valeur()).param("code", r.code())
                    .param("rang", rang).param("ordre", r.ordre()).param("type", r.type()).param("niveau", r.niveau()).update();
        }
        for (int rang = 0; rang < m.champs().size(); rang++) {
            ChampModele c = m.champs().get(rang);
            jdbc.sql("""
                    INSERT INTO modele_champ (modele_id, version, tenant_id, rang, role, type, libelle, page, x, y, largeur, hauteur, obligatoire)
                    VALUES (:id, :version, :org, :rang, :role, :type, :libelle, :page, :x, :y, :largeur, :hauteur, :obligatoire)""")
                    .param("id", m.id()).param("version", m.version()).param("org", m.organisation().valeur()).param("rang", rang)
                    .param("role", c.role()).param("type", c.type()).param("libelle", c.libelle()).param("page", c.page()).param("x", c.x())
                    .param("y", c.y()).param("largeur", c.largeur()).param("hauteur", c.hauteur()).param("obligatoire", c.obligatoire()).update();
        }
    }

    @Override
    public Optional<ModeleEnveloppe> dernier(IdentifiantOrganisation organisation, UUID id) {
        return jdbc.sql("""
                SELECT id, tenant_id, version, nom, mode, cree_le FROM modele_enveloppe
                WHERE tenant_id = :org AND id = :id ORDER BY version DESC LIMIT 1""")
                .param("org", organisation.valeur()).param("id", id).query(ModelesJdbc::entete).optional().map(this::complet);
    }

    @Override
    public Optional<ModeleEnveloppe> version(IdentifiantOrganisation organisation, UUID id, int version) {
        return jdbc.sql("SELECT id, tenant_id, version, nom, mode, cree_le FROM modele_enveloppe WHERE tenant_id = :org AND id = :id AND version = :version")
                .param("org", organisation.valeur()).param("id", id).param("version", version).query(ModelesJdbc::entete).optional()
                .map(this::complet);
    }

    @Override
    public List<ModeleEnveloppe> derniers(IdentifiantOrganisation organisation) {
        return jdbc.sql("""
                SELECT DISTINCT ON (id) id, tenant_id, version, nom, mode, cree_le FROM modele_enveloppe
                WHERE tenant_id = :org ORDER BY id, version DESC""")
                .param("org", organisation.valeur()).query(ModelesJdbc::entete).list().stream()
                .sorted(java.util.Comparator.comparing(Entete::nom, String.CASE_INSENSITIVE_ORDER)).map(this::complet).toList();
    }

    private static Entete entete(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Entete(rs.getObject("id", UUID.class), new IdentifiantOrganisation(rs.getObject("tenant_id", UUID.class)), rs.getInt("version"),
                rs.getString("nom"), rs.getString("mode"), rs.getTimestamp("cree_le"));
    }

    private ModeleEnveloppe complet(Entete e) {
        List<RoleModele> roles = jdbc.sql("SELECT code, ordre, type, niveau FROM modele_role WHERE modele_id = :id AND version = :version ORDER BY rang")
                .param("id", e.id()).param("version", e.version())
                .query((rs, n) -> new RoleModele(rs.getString("code"), rs.getInt("ordre"), rs.getString("type"), rs.getString("niveau"))).list();
        List<ChampModele> champs = jdbc.sql("""
                SELECT role, type, libelle, page, x, y, largeur, hauteur, obligatoire FROM modele_champ
                WHERE modele_id = :id AND version = :version ORDER BY rang""")
                .param("id", e.id()).param("version", e.version())
                .query((rs, n) -> new ChampModele(rs.getString("role"), rs.getString("type"), rs.getString("libelle"), rs.getInt("page"),
                        rs.getDouble("x"), rs.getDouble("y"), rs.getDouble("largeur"), rs.getDouble("hauteur"), rs.getBoolean("obligatoire"))).list();
        return new ModeleEnveloppe(e.id(), e.organisation(), e.version(), e.nom(), e.mode(), roles, champs, e.creeLe().toInstant());
    }
}
