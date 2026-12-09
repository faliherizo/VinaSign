package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.confiance.application.port.EmissionCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.application.port.ModuleCertificatsIndividuels;
import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;

/**
 * Signature par un certificat individuel éphémère (VS-173, VS-ADR-012) : une clé neuve est générée dans le module, le
 * certificat est émis par l'AC Vina sur l'identité vérifiée du signataire, l'usage signe, puis la clé est détruite —
 * toujours, y compris si l'émission ou la signature échoue. Une clé ne sert donc qu'à une signature.
 *
 * <p>Le consommateur (VS-130, PAdES personnelle) appelle ce cas d'usage dans la session du signataire authentifié avec
 * identité vérifiée : c'est ce qui place la clé sous son seul contrôle.
 */
public class SignerAvecCertificatIndividuel {

    /** Ce que le consommateur fait de la clé, le temps de l'appel. */
    @FunctionalInterface
    public interface Usage<T> {
        T avec(Signataire signataire);
    }

    /** Clé éphémère vue du consommateur : son certificat (DER) et la signature ECDSA SHA-256 de données. */
    public interface Signataire {
        byte[] certificat();

        byte[] signer(byte[] donnees);
    }

    private final ModuleCertificatsIndividuels module;
    private final EmissionCertificatIndividuel emission;
    private final GenerateurIdentifiant identifiants;

    public SignerAvecCertificatIndividuel(ModuleCertificatsIndividuels module, EmissionCertificatIndividuel emission,
                                          GenerateurIdentifiant identifiants) {
        this.module = module;
        this.emission = emission;
        this.identifiants = identifiants;
    }

    public <T> T executer(String sujet, AttestationIdentite attestation, Usage<T> usage) {
        String etiquette = "individuel-" + identifiants.suivant();
        try {
            byte[] certificat = emission.emettre(sujet, module.demander(etiquette, sujet), attestation);
            module.installer(etiquette, certificat);
            return usage.avec(new Signataire() {
                @Override
                public byte[] certificat() {
                    return certificat.clone();
                }

                @Override
                public byte[] signer(byte[] donnees) {
                    return module.signer(etiquette, donnees);
                }
            });
        } finally {
            module.detruire(etiquette);
        }
    }
}
