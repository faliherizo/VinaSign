package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.junit.jupiter.api.Test;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EtatCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.RegistreCertificats.NumeroDejaInscrit;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.RegistreCertificatsJdbc;

/** Registre des certificats émis sur PostgreSQL : unicité par AC, cohérence de la révocation, motifs au référentiel. */
class RegistreCertificatsIntegreTest extends ServiceEssai {

    private static final ProfilCertificat TSA = new ProfilCertificat("tsa", false, OptionalInt.empty(),
            Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(ProfilCertificat.HORODATAGE), true, Optional.empty(),
            Duration.ofDays(1), false);

    @Autowired
    RegistreCertificatsJdbc registre;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ConsignerOperation consigner;

    private static BigInteger numero() {
        return new BigInteger(126, new java.security.SecureRandom()).setBit(125);
    }

    private static Emission emission(BigInteger numero) {
        Instant debut = Instant.now().truncatedTo(ChronoUnit.MICROS);
        return new Emission(TSA, "CN=x", numero, debut, debut.plus(Duration.ofDays(1)));
    }

    @Test
    void un_certificat_inscrit_se_relit_bon_puis_revoque_avec_le_code_crl_de_son_motif() {
        BigInteger numero = numero();
        Emission emission = emission(numero);
        registre.inscrire("signatures", emission);
        assertThat(registre.etat("signatures", numero)).hasValue(new EtatCertificat(emission.debut(), emission.fin(), Optional.empty()));
        assertThat(registre.etat("infrastructure", numero)).as("par AC : même numéro, autre AC").isEmpty();
        jdbc.update("update certificat_emis set revoque_le = ?, motif_revocation = 'remplace' where numero = ?",
                java.sql.Timestamp.from(emission.debut()), numero.toString(16));
        assertThat(registre.etat("signatures", numero).orElseThrow().revocation())
                .hasValue(new EtatCertificat.Revocation(emission.debut(), 4));
    }

    @Test
    void un_numero_deja_inscrit_pour_l_ac_est_refuse_mais_libre_pour_une_autre() {
        BigInteger numero = numero();
        registre.inscrire("signatures", emission(numero));
        assertThatThrownBy(() -> registre.inscrire("signatures", emission(numero))).isInstanceOf(NumeroDejaInscrit.class)
                .hasMessageContaining("signatures");
        registre.inscrire("infrastructure", emission(numero));
    }

    @Test
    void la_table_refuse_une_revocation_incomplete_un_motif_hors_referentiel_ou_un_numero_mal_forme() {
        BigInteger numero = numero();
        registre.inscrire("signatures", emission(numero));
        assertThatThrownBy(() -> jdbc.update("update certificat_emis set revoque_le = now() where numero = ?", numero.toString(16)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update certificat_emis set revoque_le = now(), motif_revocation = 'invente' "
                + "where numero = ?", numero.toString(16))).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("insert into certificat_emis (autorite, numero, profil, debut, fin) "
                + "values ('signatures', '0ab', 'tsa', now(), now())")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void les_motifs_de_revocation_viennent_du_referentiel_avec_leur_code_crl() {
        assertThat(jdbc.queryForList("select code_crl from motif_revocation_certificat order by ordre", Integer.class))
                .containsExactly(0, 1, 2, 3, 4, 5, 6, 9);
    }

    /** Une CRL d'urgence non publiée laisse une trace réelle au journal, que l'exploitation retrouve par l'autorité. */
    @Test
    void une_crl_d_urgence_differee_est_consignee_au_nom_du_systeme() {
        String autorite = "signatures-" + UUID.randomUUID().toString().substring(0, 8);
        new JournalAutoriteConsigne(consigner).crlUrgenteDifferee(autorite, "module-indisponible");
        assertThat(jdbc.queryForMap("select operation, acteur, details from journal_operation where objet = ?", "crl:" + autorite))
                .containsEntry("operation", "crl-urgente-differee").containsEntry("acteur", "systeme")
                .containsEntry("details", "autorite=" + autorite + ";cause=module-indisponible");
    }
}
