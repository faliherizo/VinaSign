package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterPublications;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.LireCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.PublierCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RechercherCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.SuperviserAutorites;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.Titulaires;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RevoquerCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.MotifsRevocationJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.ExecuteurOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PointsDePublication;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.AutoriteChargee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.AutoritesEnLigne;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueCrlX509;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueX509;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.ArchiveCrlJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.RegistreCertificatsJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;

@Configuration
@EnableScheduling
public class AutoriteConfiguration {

    @Bean
    AutoritesEnLigne autoritesEnLigne(AutoriteProprietes p, PublicationProprietes publication) {
        return new AutoritesEnLigne(p.autorites().entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                e -> charger(p, e.getValue(), publication.points().map(points -> new Adresses(points, e.getKey()))))));
    }

    @Bean
    FabriqueX509 fabriqueX509(AutoritesEnLigne autorites) {
        return new FabriqueX509(autorites.parCode());
    }

    /** Adresses que portent les certificats émis par une AC : sa CRL et son propre certificat. */
    record Adresses(PointsDePublication points, String code) {
    }

    static AutoriteChargee charger(AutoriteProprietes p, AcEnLigne ac, Optional<Adresses> adresses) {
        ClePkcs11 cle = ClePkcs11.ouvrir(p.modulePkcs11(), p.pin().toCharArray(), ac.etiquette());
        return new AutoriteChargee(cle, Optional.of(ChainePem.lire(ac.certificat()).get(0)), ac.condensat(),
                adresses.map(a -> a.points().crl(a.code())), adresses.map(a -> a.points().certificat(a.code())));
    }

    @Bean
    CertificatsAcConfigures certificatsAc(AutoriteProprietes p, PublicationProprietes publication) throws Exception {
        return new CertificatsAcConfigures(publication.fichiersCertificats(p.autorites()));
    }

    @Bean
    ConsulterPublications consulterPublications(CertificatsAcConfigures certificats, PublicationProprietes publication) throws Exception {
        return new ConsulterPublications(certificats, new PolitiquesSurDisque(publication.politiques()));
    }

    @Bean
    SuperviserAutorites superviserAutorites(CertificatsAcConfigures certificats, AutoriteProprietes p, PublicationProprietes publication,
                                            ArchiveCrlJdbc archive) {
        return new SuperviserAutorites(new InventaireConfigure(certificats, p.autorites(), publication), archive);
    }

    @Bean
    RechercherCertificat rechercherCertificat(RegistreCertificatsJdbc registre, Titulaires titulaires, Clock horloge) {
        return new RechercherCertificat(registre, titulaires, horloge);
    }

    @Bean
    RegistreCertificatsJdbc registreCertificats(JdbcClient jdbc) {
        return new RegistreCertificatsJdbc(jdbc);
    }

    @Bean
    ConsulterCertificat consulterCertificat(RegistreCertificatsJdbc registre) {
        return new ConsulterCertificat(registre);
    }

    @Bean
    EmettreCertificat emettreCertificat(AutoriteProprietes p, FabriqueX509 fabrique, RegistreCertificatsJdbc registre,
                                        ConsignerOperation consigner, NumerosDeSerie numeros, Clock horloge) {
        return new EmettreCertificat(ProfilsDeConfiguration.versDomaine(p.profils()), fabrique, fabrique,
                new EmettreCertificat.Collaborateurs(registre, new JournalAutoriteConsigne(consigner), numeros, horloge));
    }

    @Bean
    ArchiveCrlJdbc archiveCrl(JdbcClient jdbc) {
        return new ArchiveCrlJdbc(jdbc);
    }

    @Bean
    PublierCrl publierCrl(CrlProprietes p, AutoritesEnLigne autorites, ArchiveCrlJdbc archive,
                          RegistreCertificatsJdbc registre, ConsignerOperation consigner, Clock horloge) {
        return new PublierCrl(p.politiques(autorites.parCode().keySet()), archive, new FabriqueCrlX509(autorites.parCode()),
                new PublierCrl.Sources(registre, new JournalAutoriteConsigne(consigner), horloge));
    }

    @Bean
    LireCrl lireCrl(ArchiveCrlJdbc archive) {
        return new LireCrl(archive);
    }

    @Bean
    PublicationCrlPlanifiee publicationCrlPlanifiee(PublierCrl publier) {
        return new PublicationCrlPlanifiee(publier);
    }

    @Bean
    RevoquerCertificat revoquerCertificat(ConsulterCertificat consulter, RegistreCertificatsJdbc registre, JdbcClient jdbc, PublierCrl crl,
                                          ConsignerOperation consigner, Clock horloge) {
        return new RevoquerCertificat(consulter, registre, new MotifsRevocationJdbc(jdbc),
                new RevoquerCertificat.Suites(crl, new JournalAutoriteConsigne(consigner), horloge));
    }

    @Bean
    ExecuteurOperation executeurRevocation(RevoquerCertificat statut) {
        return ExecuteurStatut.revocation(statut);
    }

    @Bean
    ExecuteurOperation executeurSuspension(RevoquerCertificat statut) {
        return ExecuteurStatut.suspension(statut);
    }

    @Bean
    ExecuteurOperation executeurLeveeSuspension(RevoquerCertificat statut) {
        return ExecuteurStatut.levee(statut);
    }
}
