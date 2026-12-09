package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;

/** CRL en table {@code confiance.crl_publiee} : clé (AC, numéro), déclencheur d'ajout seulement (changeset 006). */
public class ArchiveCrlJdbc implements ArchiveCrl {

    private final JdbcClient jdbc;

    public ArchiveCrlJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CrlPubliee> derniere(String autorite) {
        return jdbc.sql("select numero, debut, fin from crl_publiee where autorite = :autorite order by numero desc limit 1")
                .param("autorite", autorite).query(ArchiveCrlJdbc::crl).optional();
    }

    @Override
    public void enregistrer(String autorite, CrlPubliee crl, byte[] der) {
        try {
            jdbc.sql("insert into crl_publiee (autorite, numero, debut, fin, der) values (:autorite, :numero, :debut, :fin, :der)")
                    .param("autorite", autorite)
                    .param("numero", crl.numero())
                    .param("debut", OffsetDateTime.ofInstant(crl.debut(), ZoneOffset.UTC))
                    .param("fin", OffsetDateTime.ofInstant(crl.fin(), ZoneOffset.UTC))
                    .param("der", der)
                    .update();
        } catch (DuplicateKeyException devancee) {
            throw new NumeroCrlPris(autorite, crl.numero(), devancee);
        }
    }

    @Override
    public Optional<byte[]> courante(String autorite) {
        return jdbc.sql("select der from crl_publiee where autorite = :autorite order by numero desc limit 1")
                .param("autorite", autorite).query(byte[].class).optional();
    }

    private static CrlPubliee crl(ResultSet r, int ligne) throws SQLException {
        return new CrlPubliee(r.getLong("numero"), r.getObject("debut", OffsetDateTime.class).toInstant(),
                r.getObject("fin", OffsetDateTime.class).toInstant());
    }
}
