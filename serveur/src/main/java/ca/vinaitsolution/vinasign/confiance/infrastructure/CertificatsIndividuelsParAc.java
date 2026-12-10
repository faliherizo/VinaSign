package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.CertificatsIndividuels;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import ca.vinaitsolution.vinasign.commun.domain.SignaturePersonnelleRefusee;
import ca.vinaitsolution.vinasign.confiance.application.SignerAvecCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;
import java.util.function.Function;
import org.springframework.web.client.RestClientException;

/**
 * Certificats individuels pour les autres contextes (VS-130) : l'identité vérifiée devient l'attestation transmise à
 * l'AC Vina (VS-173). Un refus ou une panne de l'AC devient un refus métier que le signataire peut lever en réessayant ;
 * une erreur de l'usage lui-même remonte telle quelle.
 */
public class CertificatsIndividuelsParAc implements CertificatsIndividuels {

    private final SignerAvecCertificatIndividuel signer;

    public CertificatsIndividuelsParAc(SignerAvecCertificatIndividuel signer) {
        this.signer = signer;
    }

    @Override
    public <T> T avec(String sujet, IdentiteVerifiee i, Function<CleIndividuelle, T> usage) {
        AttestationIdentite attestation = new AttestationIdentite(i.fournisseur(), i.methode(), i.assurance(), i.reference(), i.verifieeLe());
        try {
            return signer.executer(sujet, attestation, s -> usage.apply(new CleIndividuelle() {
                @Override
                public byte[] certificat() {
                    return s.certificat();
                }

                @Override
                public byte[] signer(byte[] donnees) {
                    return s.signer(donnees);
                }
            }));
        } catch (RestClientException refus) {
            throw SignaturePersonnelleRefusee.indisponible();
        }
    }
}
