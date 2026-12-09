package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.AutoriteDeCertification;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.JournalEmissionIndividuelle;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.PreuveDePossession;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.AttestationIdentite;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.PolitiqueIndividuelle;
import java.time.Clock;

/**
 * Émission d'un certificat individuel éphémère sur identité vérifiée (VS-173, VS-ADR-012) : politique individuelle,
 * preuve de possession, émission par l'AC (registre, journal de l'autorité), puis trace de l'attestation. Aucun
 * opérateur : la vérification d'enregistrement est celle du fournisseur d'identité, attestée par la plateforme.
 */
public class EmettreCertificatIndividuel {

    private final PolitiqueIndividuelle politique;
    private final PreuveDePossession preuve;
    private final AutoriteDeCertification autorite;
    private final Traces traces;

    public EmettreCertificatIndividuel(PolitiqueIndividuelle politique, PreuveDePossession preuve, AutoriteDeCertification autorite,
                                       Traces traces) {
        this.politique = politique;
        this.preuve = preuve;
        this.autorite = autorite;
        this.traces = traces;
    }

    /** Journal et horloge. */
    public record Traces(JournalEmissionIndividuelle journal, Clock horloge) {
    }

    public record Requete(String autorite, String profil, String sujet, byte[] demandePkcs10, AttestationIdentite attestation,
                          Operateur demandeur) {
    }

    public CertificatEmis emettre(Requete requete) {
        ObjetDemande objet = politique.exigerAdmissible(new ObjetDemande(requete.autorite(), requete.profil(), requete.sujet(),
                preuve.clePublique(requete.demandePkcs10())), requete.attestation(), traces.horloge().instant());
        CertificatEmis certificat = autorite.emettre(objet);
        traces.journal().emis(requete.demandeur(), objet, requete.attestation(), certificat);
        return certificat;
    }
}
