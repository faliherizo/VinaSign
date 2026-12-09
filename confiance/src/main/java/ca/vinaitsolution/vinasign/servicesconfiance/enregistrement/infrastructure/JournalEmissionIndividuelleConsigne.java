package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.JournalEmissionIndividuelle;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.AttestationIdentite;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.util.Map;

/**
 * Consigne chaque certificat individuel émis : la plateforme qui l'a demandé, le certificat (numéro de série), l'AC et le
 * profil, et l'attestation d'identité qui en tient lieu de vérification d'enregistrement. Jamais le sujet.
 */
public final class JournalEmissionIndividuelleConsigne implements JournalEmissionIndividuelle {

    private static final CodeOperation EMIS = new CodeOperation("certificat-individuel-emis");

    private final ConsignerOperation consigner;

    public JournalEmissionIndividuelleConsigne(ConsignerOperation consigner) {
        this.consigner = consigner;
    }

    @Override
    public void emis(Operateur demandeur, ObjetDemande objet, AttestationIdentite attestation, CertificatEmis certificat) {
        consigner.consigner(EMIS, new Reference(demandeur.reference()), new Reference("certificat:" + certificat.numero()),
                new Details(Map.of("autorite", objet.autorite(), "profil", objet.profil(), "fournisseur", attestation.fournisseur(),
                        "methode", attestation.methode(), "assurance", attestation.assurance(), "verification", attestation.reference(),
                        "verifieeLe", attestation.verifieeLe().toString())));
    }
}
