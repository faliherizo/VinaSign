package ca.vinaitsolution.vinasign.signature.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis;
import ca.vinaitsolution.vinasign.commun.application.port.FournisseursDeConfiance;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import ca.vinaitsolution.vinasign.signature.application.port.CachetsDesOrganisations;
import ca.vinaitsolution.vinasign.signature.application.port.CleDeSignature;
import ca.vinaitsolution.vinasign.signature.domain.AlgorithmeSignature;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.function.Function;

/**
 * Cachet propre de l'organisation d'abord (VS-171) : une organisation servie par la plateforme et dont le cachet a été
 * émis par l'AC Vina signe en son nom, avec sa clé du module. Sinon, rien ne change : cachet de la plateforme tant que
 * le sien n'est pas émis, adaptateur tiers si l'organisation en a choisi un (VS-157), qui garde la priorité.
 */
public class CachetsPropresDesOrganisations implements CachetsDesOrganisations {

    private final CachetsDesOrganisations parFournisseur;
    private final FournisseursDeConfiance fournisseurs;
    private final Propres propres;

    /**
     * @param plateforme code de l'adaptateur de la plateforme, seul à signer par les cachets de l'AC Vina
     * @param cachet     construit le cachet PAdES d'une clé, avec l'horodatage de la plateforme
     */
    public record Propres(CachetsEmis emis, String plateforme, Function<CleDeSignature, Cachet> cachet) {
    }

    public CachetsPropresDesOrganisations(CachetsDesOrganisations parFournisseur, FournisseursDeConfiance fournisseurs, Propres propres) {
        this.parFournisseur = parFournisseur;
        this.fournisseurs = fournisseurs;
        this.propres = propres;
    }

    @Override
    public Cachet de(IdentifiantOrganisation organisation) {
        return de(organisation, null);
    }

    @Override
    public Cachet de(IdentifiantOrganisation organisation, String juridiction) {
        if (!propres.plateforme().equals(fournisseurs.adaptateur(organisation, juridiction))) {
            return parFournisseur.de(organisation, juridiction);
        }
        return propres.emis().de(organisation).map(emis -> propres.cachet().apply(new Cle(emis)))
                .orElseGet(() -> parFournisseur.de(organisation, juridiction));
    }

    /** Les clés de cachet de l'AC Vina sont ECDSA P-256 (VS-171) : le module ne génère que celles-là. */
    record Cle(CachetsEmis.CachetEmis emis) implements CleDeSignature {

        @Override
        public byte[] signerEmpreinte(byte[] sha256) {
            return emis.signerEmpreinte(sha256);
        }

        @Override
        public AlgorithmeSignature algorithme() {
            return AlgorithmeSignature.ECDSA_SHA256;
        }

        @Override
        public List<X509Certificate> chaine() {
            return emis.chaine();
        }
    }
}
