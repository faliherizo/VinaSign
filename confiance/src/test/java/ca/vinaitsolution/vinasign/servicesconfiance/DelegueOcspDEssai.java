package ca.vinaitsolution.vinasign.servicesconfiance;

import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.AutoriteChargee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueX509;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;

/** Délégué OCSP d'essai émis par une AC dont la clé est dans le module, comme en production (profil délégué OCSP). */
public final class DelegueOcspDEssai {

    public static final ProfilCertificat PROFIL = new ProfilCertificat("delegue-ocsp", false, OptionalInt.empty(),
            Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(ProfilCertificat.SIGNATURE_OCSP), false, Optional.empty(),
            Duration.ofHours(6), true);
    private static final AtomicLong SERIE = new AtomicLong(0x0C5B);

    private DelegueOcspDEssai() {
    }

    public static X509Certificate emettre(JetonSoftHsm ac, X509Certificate certificatAc, PublicKey cle) throws Exception {
        var fabrique = new FabriqueX509(Map.of("ac", new AutoriteChargee(new ClePkcs11(ac.module, ac.paire.getPrivate()),
                Optional.of(certificatAc), "SHA-256", Optional.empty(), Optional.empty())));
        Instant debut = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        byte[] der = fabrique.emettre("ac", new Emission(PROFIL, "CN=OCSP ESSAI,O=Vina IT Solution (ESSAI),C=CA",
                BigInteger.valueOf(SERIE.getAndIncrement()), debut, debut.plus(Duration.ofHours(6))), cle);
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
    }
}
