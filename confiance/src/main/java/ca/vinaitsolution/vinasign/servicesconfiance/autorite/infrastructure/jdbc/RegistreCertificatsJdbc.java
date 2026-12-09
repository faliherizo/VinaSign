package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc;

import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EtatCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InscriptionRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.LectureRegistre;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.RegistreCertificats;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.RegistreDesRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueRevocation;

/**
 * Registre en table {@code confiance.certificat_emis} : le numéro de série y est en hexadécimal minuscule sans zéro de
 * tête (contrainte de la table), la date de révocation et son motif sont présents ensemble ou absents ensemble.
 */
public class RegistreCertificatsJdbc implements RegistreCertificats, LectureRegistre, RegistreDesRevocations, InscriptionRevocations {

    private final JdbcClient jdbc;

    public RegistreCertificatsJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void inscrire(String autorite, Emission emission) {
        try {
            jdbc.sql("insert into certificat_emis (autorite, numero, profil, debut, fin) "
                            + "values (:autorite, :numero, :profil, :debut, :fin)")
                    .param("autorite", autorite)
                    .param("numero", emission.numero().toString(16))
                    .param("profil", emission.profil().code())
                    .param("debut", horodatage(emission.debut()))
                    .param("fin", horodatage(emission.fin()))
                    .update();
        } catch (DuplicateKeyException doublon) {
            throw new NumeroDejaInscrit(autorite, doublon);
        }
    }

    @Override
    public Optional<EtatCertificat> etat(String autorite, BigInteger numero) {
        return jdbc.sql("select c.debut, c.fin, c.revoque_le, m.code_crl from certificat_emis c "
                        + "left join motif_revocation_certificat m on m.code = c.motif_revocation "
                        + "where c.autorite = :autorite and c.numero = :numero")
                .param("autorite", autorite)
                .param("numero", numero.toString(16))
                .query(RegistreCertificatsJdbc::etat).optional();
    }

    @Override
    public List<CertificatRevoque> revoques(String autorite, Instant maintenant) {
        return jdbc.sql("select c.numero, c.revoque_le, m.code_crl from certificat_emis c "
                        + "join motif_revocation_certificat m on m.code = c.motif_revocation "
                        + "where c.autorite = :autorite and c.revoque_le is not null and c.fin > :maintenant order by c.numero")
                .param("autorite", autorite)
                .param("maintenant", horodatage(maintenant))
                .query((r, ligne) -> new CertificatRevoque(new BigInteger(r.getString("numero"), 16),
                        r.getObject("revoque_le", OffsetDateTime.class).toInstant(), r.getInt("code_crl")))
                .list();
    }

    /** Mise à jour conditionnée par le statut lu : en vigueur, ou le motif portant la valeur CRLReason attendue. */
    @Override
    public void inscrire(String autorite, BigInteger numero, String motif, Instant le, OptionalInt attendu) {
        String condition = attendu.isEmpty() ? "motif_revocation is null"
                : "motif_revocation in (select code from motif_revocation_certificat where code_crl = :attendu)";
        int modifies = jdbc.sql("update certificat_emis set revoque_le = :le, motif_revocation = :motif "
                        + "where autorite = :autorite and numero = :numero and " + condition)
                .param("le", horodatage(le))
                .param("motif", motif)
                .param("autorite", autorite)
                .param("numero", numero.toString(16))
                .param("attendu", attendu.orElse(-1))
                .update();
        exigerUneLigne(modifies);
    }

    @Override
    public void lever(String autorite, BigInteger numero) {
        exigerUneLigne(jdbc.sql("update certificat_emis set revoque_le = null, motif_revocation = null "
                        + "where autorite = :autorite and numero = :numero "
                        + "and motif_revocation in (select code from motif_revocation_certificat where code_crl = :suspension)")
                .param("autorite", autorite)
                .param("numero", numero.toString(16))
                .param("suspension", PolitiqueRevocation.SUSPENSION)
                .update());
    }

    private static void exigerUneLigne(int modifies) {
        if (modifies != 1) {
            throw new StatutModifieEntreTemps();
        }
    }

    private static EtatCertificat etat(ResultSet r, int ligne) throws SQLException {
        OffsetDateTime revoqueLe = r.getObject("revoque_le", OffsetDateTime.class);
        Optional<EtatCertificat.Revocation> revocation = revoqueLe == null ? Optional.empty()
                : Optional.of(new EtatCertificat.Revocation(revoqueLe.toInstant(), r.getInt("code_crl")));
        return new EtatCertificat(r.getObject("debut", OffsetDateTime.class).toInstant(),
                r.getObject("fin", OffsetDateTime.class).toInstant(), revocation);
    }

    private static OffsetDateTime horodatage(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
