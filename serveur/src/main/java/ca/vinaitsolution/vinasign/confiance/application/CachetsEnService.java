package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.SignatureCachets;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import java.io.ByteArrayInputStream;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Cachet en service d'une organisation (VS-171) : parmi ses cachets émis, celui dont le certificat n'a pas expiré et
 * expire le plus tard. Pendant un renouvellement, l'ancien et le nouveau sont émis ensemble ; le nouveau prend la
 * relève dès son émission, sans attendre l'expiration de l'ancien.
 */
public class CachetsEnService implements CachetsEmis {

    private final CachetsOrganisation cachets;
    private final SignatureCachets module;
    private final List<X509Certificate> autorite;
    private final Clock horloge;

    /** @param autorite certificats de l'AC émettrice puis de la racine, joints après celui du cachet */
    public CachetsEnService(CachetsOrganisation cachets, SignatureCachets module, List<X509Certificate> autorite, Clock horloge) {
        this.cachets = cachets;
        this.module = module;
        this.autorite = List.copyOf(autorite);
        this.horloge = horloge;
    }

    @Override
    public Optional<CachetEmis> de(IdentifiantOrganisation organisation) {
        var maintenant = horloge.instant();
        return cachets.emisDe(organisation).stream()
                .filter(c -> c.suivi().certificat().filter(certificat -> certificat.expireLe().isAfter(maintenant)).isPresent())
                .max(Comparator.comparing((CachetOrganisation c) -> c.suivi().certificat().orElseThrow().expireLe()))
                .map(this::enService);
    }

    private CachetEmis enService(CachetOrganisation cachet) {
        List<X509Certificate> chaine = new ArrayList<>();
        chaine.add(certificat(cachet.suivi().certificat().orElseThrow()));
        chaine.addAll(autorite);
        return new Emis(cachet.etiquette(), List.copyOf(chaine), module);
    }

    static X509Certificate certificat(CertificatCachet certificat) {
        try {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(certificat.der()));
        } catch (CertificateException e) {
            throw new IllegalStateException("Certificat du cachet n° " + certificat.numero() + " illisible.", e);
        }
    }

    private record Emis(String etiquette, List<X509Certificate> chaine, SignatureCachets module) implements CachetEmis {

        @Override
        public byte[] signerEmpreinte(byte[] sha256) {
            if (sha256 == null || sha256.length != 32) {
                throw new IllegalArgumentException("Empreinte SHA-256 de 32 octets attendue.");
            }
            return module.signerEmpreinte(etiquette, sha256);
        }
    }
}
