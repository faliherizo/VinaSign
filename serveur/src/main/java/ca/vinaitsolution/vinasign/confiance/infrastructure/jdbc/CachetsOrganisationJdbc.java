package ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetDevance;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Cachets des organisations dans PostgreSQL (changeset 040). Chaque étape est une mise à jour conditionnée par l'état
 * précédent : de deux répliques qui traitent le même cachet, une seule l'enregistre, l'autre reçoit {@link CachetDevance}.
 * L'index unique partiel refuse un second cachet en cours de demande pour une organisation.
 */
@Component
class CachetsOrganisationJdbc implements CachetsOrganisation {

    private static final String COLONNES = "c.id, c.organisation, c.sujet, c.demandeur, c.cree_le, c.etat, c.demande, c.numero, c.certificat, c.expire_le, c.motif";

    private final NamedParameterJdbcTemplate jdbc;

    CachetsOrganisationJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void ajouter(CachetOrganisation c) {
        try {
            jdbc.update("""
                    INSERT INTO cachet_organisation (id, organisation, sujet, demandeur, cree_le, etat)
                    VALUES (:id, :organisation, :sujet, :demandeur, :creeLe, :etat)""", new MapSqlParameterSource("id", c.id())
                    .addValue("organisation", c.organisation().valeur()).addValue("sujet", c.origine().sujet())
                    .addValue("demandeur", c.origine().demandeur()).addValue("creeLe", Timestamp.from(c.origine().le()))
                    .addValue("etat", c.etat().code()));
        } catch (DuplicateKeyException enCours) {
            throw new CachetDevance();
        }
    }

    @Override
    public void avancer(CachetOrganisation precedent, CachetOrganisation suivant) {
        var certificat = suivant.suivi().certificat();
        int modifies = jdbc.update("""
                UPDATE cachet_organisation SET etat = :etat, demande = :demande, numero = :numero, certificat = :certificat,
                  expire_le = :expireLe, motif = :motif
                WHERE id = :id AND etat = :precedent""", new MapSqlParameterSource("id", suivant.id())
                .addValue("etat", suivant.etat().code()).addValue("precedent", precedent.etat().code())
                .addValue("demande", suivant.suivi().demande().orElse(null))
                .addValue("numero", certificat.map(CertificatCachet::numero).orElse(null))
                .addValue("certificat", certificat.map(CertificatCachet::der).orElse(null))
                .addValue("expireLe", certificat.map(x -> Timestamp.from(x.expireLe())).orElse(null))
                .addValue("motif", suivant.suivi().motif().orElse(null)));
        if (modifies == 0) {
            throw new CachetDevance();
        }
    }

    @Override
    public List<CachetOrganisation> parEtat(EtatCachet etat) {
        return jdbc.query("SELECT " + COLONNES + " FROM cachet_organisation c WHERE c.etat = :etat ORDER BY c.cree_le",
                new MapSqlParameterSource("etat", etat.code()), CachetsOrganisationJdbc::cachet);
    }

    @Override
    public List<CachetOrganisation> emisSansSuccesseurAvant(Instant limite) {
        return jdbc.query("SELECT " + COLONNES + """
                 FROM cachet_organisation c WHERE c.etat = 'emis' AND c.expire_le <= :limite
                AND NOT EXISTS (SELECT 1 FROM cachet_organisation n WHERE n.organisation = c.organisation AND n.cree_le > c.cree_le)
                ORDER BY c.expire_le""", new MapSqlParameterSource("limite", Timestamp.from(limite)), CachetsOrganisationJdbc::cachet);
    }

    @Override
    public List<CachetOrganisation> emisDe(IdentifiantOrganisation organisation) {
        return jdbc.query("SELECT " + COLONNES + " FROM cachet_organisation c WHERE c.etat = 'emis' AND c.organisation = :organisation ORDER BY c.cree_le",
                new MapSqlParameterSource("organisation", organisation.valeur()), CachetsOrganisationJdbc::cachet);
    }

    private static CachetOrganisation cachet(ResultSet r, int ligne) throws SQLException {
        var origine = new CachetOrganisation.Origine(new IdentifiantOrganisation(r.getObject("organisation", UUID.class)), r.getString("sujet"),
                r.getString("demandeur"), r.getTimestamp("cree_le").toInstant());
        Timestamp expire = r.getTimestamp("expire_le");
        Optional<CertificatCachet> certificat = expire == null ? Optional.empty()
                : Optional.of(new CertificatCachet(r.getString("numero"), r.getBytes("certificat"), expire.toInstant()));
        var suivi = new CachetOrganisation.Suivi(Optional.ofNullable(r.getObject("demande", UUID.class)), certificat,
                Optional.ofNullable(r.getString("motif")));
        return new CachetOrganisation(r.getObject("id", UUID.class), origine, EtatCachet.deCode(r.getString("etat")), suivi);
    }
}
