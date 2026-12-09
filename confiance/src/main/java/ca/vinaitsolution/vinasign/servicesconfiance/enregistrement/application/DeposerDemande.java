package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.DemandesCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.Identifiants;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.JournalEnregistrement;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.PreuveDePossession;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Depot;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.PolitiqueEnregistrement;
import java.time.Clock;

/**
 * Dépôt d'une demande de certificat (VS-172) : profil ouvert à l'enregistrement, preuve de possession de la clé, puis
 * conservation et trace. Le sujet arrive vérifié par la plateforme (organisation vérifiée, VS-122) ; il n'est jamais
 * repris de la demande PKCS#10, que son porteur rédige.
 */
public class DeposerDemande {

    private final PolitiqueEnregistrement politique;
    private final PreuveDePossession preuve;
    private final Collaborateurs collaborateurs;

    public DeposerDemande(PolitiqueEnregistrement politique, PreuveDePossession preuve, Collaborateurs collaborateurs) {
        this.politique = politique;
        this.preuve = preuve;
        this.collaborateurs = collaborateurs;
    }

    /** Conservation, trace, identifiants et horloge. */
    public record Collaborateurs(DemandesCertificat demandes, JournalEnregistrement journal, Identifiants identifiants,
                                 Clock horloge) {
    }

    public record Requete(String autorite, String profil, String sujet, byte[] demandePkcs10, Operateur demandeur) {
    }

    public DemandeCertificat deposer(Requete requete) {
        ObjetDemande objet = politique.exigerAdmissible(new ObjetDemande(requete.autorite(), requete.profil(), requete.sujet(),
                preuve.clePublique(requete.demandePkcs10())));
        DemandeCertificat demande = DemandeCertificat.deposer(collaborateurs.identifiants().suivant(), objet,
                new Depot(requete.demandeur(), collaborateurs.horloge().instant()));
        collaborateurs.demandes().enregistrer(demande);
        collaborateurs.journal().deposee(demande);
        return demande;
    }
}
