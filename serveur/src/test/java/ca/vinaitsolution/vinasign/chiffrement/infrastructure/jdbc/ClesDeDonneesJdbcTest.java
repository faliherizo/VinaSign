package ca.vinaitsolution.vinasign.chiffrement.infrastructure.jdbc;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.chiffrement.application.port.ClesDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationInaccessible;
import ca.vinaitsolution.vinasign.commun.application.port.ExecutionOrganisation;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Clés de données (VS-133) sur la vraie base : deux configurations simultanées ne retiennent jamais deux fois la même version. */
@SpringBootTest
@Import({PostgresDeTest.class, ApplicationsDeTest.class})
class ClesDeDonneesJdbcTest {

    private static final String SYSTEME = "plateforme:essai";

    @Autowired ClesDeDonnees cles;
    @Autowired ExecutionOrganisation execution;
    @Autowired ApplicationsDeTest applications;

    @Test
    void une_version_deja_retenue_par_une_configuration_concurrente_est_refusee_sans_ecraser_la_premiere() {
        IdentifiantOrganisation org = new IdentifiantOrganisation(applications.enregistrer().organisation());
        Instant t = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        CleDeDonnees premiere = new CleDeDonnees(org, 1, "plateforme", "a", new byte[40], t);
        CleDeDonnees concurrente = new CleDeDonnees(org, 1, "plateforme", "b", new byte[40], t);
        execution.pour(org, SYSTEME, () -> {
            cles.ajouter(premiere);
            return null;
        });
        assertThrows(CleOrganisationInaccessible.class, () -> execution.pour(org, SYSTEME, () -> {
            cles.ajouter(concurrente);
            return null;
        }), "l'autre configuration, dans sa propre transaction, est invitée à recommencer");
        CleDeDonnees retenue = execution.pour(org, SYSTEME, () -> cles.active(org)).orElseThrow();
        assertEquals("a", retenue.uriCle(), "la première configuration reste la clé retenue");
    }
}
