package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.JournalDesCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.JournalDesEmissions;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.JournalDesRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ChangementStatut;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;

/**
 * Consigne au journal des opérations (VS-155) chaque émission (AC, profil, échéance ; jamais le sujet), chaque CRL et
 * chaque changement de statut d'un certificat, au nom de l'opération sensible qui l'a décidé (VS-174).
 */
public final class JournalAutoriteConsigne implements JournalDesEmissions, JournalDesCrl, JournalDesRevocations {

    private static final CodeOperation CERTIFICAT_EMIS = new CodeOperation("certificat-emis");
    private static final CodeOperation CRL_PUBLIEE = new CodeOperation("crl-publiee");
    private static final CodeOperation CRL_DIFFEREE = new CodeOperation("crl-urgente-differee");
    private static final CodeOperation STATUT_CHANGE = new CodeOperation("statut-certificat-change");
    private static final Reference SYSTEME = new Reference("systeme");

    private final ConsignerOperation consigner;

    public JournalAutoriteConsigne(ConsignerOperation consigner) {
        this.consigner = consigner;
    }

    @Override
    public void emis(String autorite, Emission emission) {
        consigner.consigner(CERTIFICAT_EMIS, SYSTEME, new Reference(emission.reference()), new Details(Map.of(
                "autorite", autorite, "profil", emission.profil().code(), "fin", emission.fin().toString())));
    }

    @Override
    public void publiee(String autorite, CrlPubliee crl) {
        consigner.consigner(CRL_PUBLIEE, SYSTEME, new Reference("crl:" + autorite + "." + crl.numero()), new Details(Map.of(
                "autorite", autorite, "numero", Long.toString(crl.numero()), "fin", crl.fin().toString())));
    }

    @Override
    public void statutChange(String autorite, BigInteger numero, ChangementStatut changement, String operation) {
        String hex = numero.toString(16);
        Map<String, String> details = new HashMap<>(Map.of("autorite", autorite, "numero", hex, "motif", changement.motif()));
        changement.compromission().ifPresent(date -> details.put("dateCompromission", date.toString()));
        consigner.consigner(STATUT_CHANGE, new Reference(operation), new Reference("certificat:" + autorite + "." + hex), new Details(details));
    }

    @Override
    public void crlUrgenteDifferee(String autorite, String cause) {
        consigner.consigner(CRL_DIFFEREE, SYSTEME, new Reference("crl:" + autorite), new Details(Map.of("autorite", autorite, "cause", cause)));
    }
}
