package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.jdbc;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.DemandesCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.Dossier;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Decision;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeDejaDecidee;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Depot;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.EtatDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Demandes en table {@code confiance.demande_certificat}. La décision ne s'inscrit que sur une demande encore en attente
 * (mise à jour conditionnelle) ; la table refuse en outre qu'un approbateur soit le demandeur.
 */
public class DemandesCertificatJdbc implements DemandesCertificat {

    private static final String EN_ATTENTE = EtatDemande.EN_ATTENTE.code();

    private final JdbcClient jdbc;

    public DemandesCertificatJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void enregistrer(DemandeCertificat d) {
        jdbc.sql("insert into demande_certificat (id, autorite, profil, sujet, cle_publique, demandeur, deposee_le, etat) "
                        + "values (:id, :autorite, :profil, :sujet, :cle, :demandeur, :le, :etat)")
                .param("id", d.id()).param("autorite", d.objet().autorite()).param("profil", d.objet().profil())
                .param("sujet", d.objet().sujet()).param("cle", d.objet().cle())
                .param("demandeur", d.depot().demandeur().identifiant()).param("le", horodatage(d.depot().le()))
                .param("etat", EN_ATTENTE).update();
    }

    @Override
    public Optional<Dossier> trouver(UUID id) {
        return jdbc.sql("select * from demande_certificat where id = :id").param("id", id)
                .query(DemandesCertificatJdbc::dossier).optional();
    }

    @Override
    public void decider(DemandeCertificat decidee) {
        Decision decision = decidee.decision().orElseThrow();
        int lignes = jdbc.sql("update demande_certificat set etat = :etat, approbateur = :approbateur, decidee_le = :le, "
                        + "motif_refus = :motif where id = :id and etat = :attente")
                .param("etat", decidee.etat().code()).param("approbateur", decision.approbateur().identifiant())
                .param("le", horodatage(decision.le())).param("motif", decision.motif().map(MotifRefus::code).orElse(null))
                .param("id", decidee.id()).param("attente", EN_ATTENTE).update();
        if (lignes == 0) {
            throw new DemandeDejaDecidee();
        }
    }

    @Override
    public void annuler(DemandeCertificat approuvee) {
        jdbc.sql("update demande_certificat set etat = :attente, approbateur = null, decidee_le = null "
                        + "where id = :id and etat = :approuvee and certificat is null")
                .param("attente", EN_ATTENTE).param("id", approuvee.id()).param("approuvee", EtatDemande.APPROUVEE.code()).update();
    }

    @Override
    public void delivrer(UUID id, CertificatEmis certificat) {
        jdbc.sql("update demande_certificat set numero_certificat = :numero, certificat = :der where id = :id")
                .param("numero", certificat.numero()).param("der", certificat.der()).param("id", id).update();
    }

    private static Dossier dossier(ResultSet r, int ligne) throws SQLException {
        ObjetDemande objet = new ObjetDemande(r.getString("autorite"), r.getString("profil"), r.getString("sujet"),
                r.getBytes("cle_publique"));
        Depot depot = new Depot(new Operateur(r.getString("demandeur")), instant(r, "deposee_le"));
        String approbateur = r.getString("approbateur");
        Optional<Decision> decision = approbateur == null ? Optional.empty() : Optional.of(new Decision(new Operateur(approbateur),
                instant(r, "decidee_le"), Optional.ofNullable(r.getString("motif_refus")).map(MotifRefus::new)));
        byte[] der = r.getBytes("certificat");
        Optional<CertificatEmis> certificat = der == null ? Optional.empty()
                : Optional.of(new CertificatEmis(r.getString("numero_certificat"), der));
        return new Dossier(new DemandeCertificat(r.getObject("id", UUID.class), objet, depot, decision), certificat);
    }

    private static Instant instant(ResultSet r, String colonne) throws SQLException {
        return r.getObject(colonne, OffsetDateTime.class).toInstant();
    }

    private static OffsetDateTime horodatage(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
