package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.JournalEnregistrement;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Decision;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.util.HashMap;
import java.util.Map;

/**
 * Consigne au journal de confiance chaque dépôt et chaque décision : l'opérateur (référence opaque), la demande, l'AC
 * et le profil ; le certificat délivré ou le motif du refus. Jamais le sujet, qui peut nommer une personne.
 */
public final class JournalEnregistrementConsigne implements JournalEnregistrement {

    private static final CodeOperation DEPOSEE = new CodeOperation("demande-certificat-deposee");
    private static final CodeOperation APPROUVEE = new CodeOperation("demande-certificat-approuvee");
    private static final CodeOperation REFUSEE = new CodeOperation("demande-certificat-refusee");

    private final ConsignerOperation consigner;

    public JournalEnregistrementConsigne(ConsignerOperation consigner) {
        this.consigner = consigner;
    }

    @Override
    public void deposee(DemandeCertificat demande) {
        consigner.consigner(DEPOSEE, new Reference(demande.depot().demandeur().reference()), new Reference(demande.reference()),
                new Details(objet(demande)));
    }

    @Override
    public void approuvee(DemandeCertificat demande, CertificatEmis certificat) {
        Map<String, String> details = objet(demande);
        details.put("certificat", certificat.numero());
        consigner.consigner(APPROUVEE, approbateur(demande), new Reference(demande.reference()), new Details(details));
    }

    @Override
    public void refusee(DemandeCertificat demande) {
        Map<String, String> details = objet(demande);
        details.put("motif", decision(demande).motif().orElseThrow().code());
        consigner.consigner(REFUSEE, approbateur(demande), new Reference(demande.reference()), new Details(details));
    }

    private static Map<String, String> objet(DemandeCertificat demande) {
        return new HashMap<>(Map.of("autorite", demande.objet().autorite(), "profil", demande.objet().profil()));
    }

    private static Reference approbateur(DemandeCertificat demande) {
        return new Reference(decision(demande).approbateur().reference());
    }

    private static Decision decision(DemandeCertificat demande) {
        return demande.decision().orElseThrow();
    }
}
