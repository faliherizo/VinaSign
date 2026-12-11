package ca.vinaitsolution.vinasign.bdd;

import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.CourrielDeTest;
import ca.vinaitsolution.vinasign.support.FournisseurIdentiteDeTest;
import ca.vinaitsolution.vinasign.support.InvitationsCapturees;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import ca.vinaitsolution.vinasign.support.StockageDeTest;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * Les scénarios tournent sur la vraie pile et la vraie base (PostgreSQL de Testcontainers), avec les mêmes doubles que
 * les tests d'API : applications clientes enregistrées comme par l'administration, référentiels écrits en base.
 */
@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresDeTest.class, ApplicationsDeTest.class, ReferentielsSql.class, InvitationsCapturees.class, Api.class,
        StockageDeTest.class, EtapesSignatureConfiguration.class, FournisseurIdentiteDeTest.class, CourrielDeTest.class,
        EtapesIntegrationWebhooks.Recepteur.class, EtapesFacturation.Prestataire.class,
        EtapesOrganisationInscription.Dns.class, EtapesSessionVerificationIdentite.Fournisseur.class,
        EtapesAccesBacASable.Plateforme.class, EtapesCachetOrganisation.Autorite.class, EtapesSignatureHorodatage.Autorite.class,
        EtapesCertificatIndividuel.Module.class, EtapesCleDonnees.Coffre.class, EtapesAncresDeConfiance.Publication.class,
        EtapesConsoleConfiance.Console.class})
// Cachets d'organisation (VS-171) activés ici et non par EtapesCachetOrganisation.Autorite : la condition
// d'activation est lue avant les propriétés dynamiques.
@TestPropertySource(properties = {"vinasign.origines-autorisees=https://portail.exemple", "vinasign.confiance.cachets.actif=true",
        "vinasign.confiance.individuels.actif=true",
        "vinasign.confiance.cachets.intervalle=P1D",
        // Coffre Azure d'essai (VS-133) : servi en http sur 127.0.0.1 ; clé déballée jamais gardée, pour éprouver la révocation.
        "vinasign.chiffrement.azure.actif=true", "vinasign.chiffrement.azure.http-local=true", "vinasign.chiffrement.duree-cache=PT0S"})
public class ContexteBdd {
}
