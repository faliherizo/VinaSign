package ca.vinaitsolution.vinasign.servicesconfiance;

import java.io.ByteArrayInputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import org.springframework.context.ApplicationContext;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.PublierCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.JournalAutoriteConsigne;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.AutoritesEnLigne;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueCrlX509;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.ArchiveCrlJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.RegistreCertificatsJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;

/**
 * Publie sur demande la CRL d'une AC du service d'essai, avec ses vrais adaptateurs : l'horloge est avancée juste ce
 * qu'il faut pour que la période (une seconde) soit échue, sans attendre. Les essais partagent la base : le numéro
 * continue celui de la CRL précédente, quel que soit l'essai qui l'a publiée.
 */
public final class CrlDEssai {

    public static final Duration PERIODE = Duration.ofSeconds(1);
    private static final Duration VALIDITE = Duration.ofHours(1);

    private CrlDEssai() {
    }

    public static synchronized CrlPubliee publier(ApplicationContext contexte, String autorite) {
        ArchiveCrlJdbc archive = contexte.getBean(ArchiveCrlJdbc.class);
        Instant echeance = archive.derniere(autorite).map(crl -> crl.debut().plus(PERIODE)).orElse(Instant.EPOCH);
        Instant instant = attendre(echeance);
        AutoritesEnLigne autorites = contexte.getBean(AutoritesEnLigne.class);
        return new PublierCrl(Map.of(autorite, new PolitiqueCrl(PERIODE, VALIDITE)), archive,
                new FabriqueCrlX509(autorites.parCode()), new PublierCrl.Sources(contexte.getBean(RegistreCertificatsJdbc.class),
                        new JournalAutoriteConsigne(contexte.getBean(ConsignerOperation.class)),
                        Clock.fixed(instant, ZoneOffset.UTC)))
                .publierSiNecessaire(autorite).orElseThrow();
    }

    /**
     * Attend l'échéance de la période plutôt que de dater la CRL dans le futur : une CRL future suspendrait, à raison, la
     * CRL d'urgence publiée juste après par un autre essai sur la même base (horloge réelle « revenue en arrière »).
     */
    private static Instant attendre(Instant echeance) {
        Instant maintenant = Instant.now();
        while (maintenant.isBefore(echeance)) {
            try {
                Thread.sleep(Duration.between(maintenant, echeance).toMillis() + 1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            maintenant = Instant.now();
        }
        return maintenant;
    }

    public static X509CRL lire(byte[] der) throws Exception {
        return (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(der));
    }
}
