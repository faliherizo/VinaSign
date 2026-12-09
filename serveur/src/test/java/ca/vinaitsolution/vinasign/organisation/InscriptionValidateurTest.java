package ca.vinaitsolution.vinasign.organisation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import ca.vinaitsolution.vinasign.commun.application.port.ExecutionOrganisation;
import ca.vinaitsolution.vinasign.commun.application.port.PublicationEvenements;
import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.commun.domain.EvenementMetier;
import ca.vinaitsolution.vinasign.organisation.application.AdministrerOrganisations;
import ca.vinaitsolution.vinasign.organisation.application.InscrireOrganisation;
import ca.vinaitsolution.vinasign.organisation.application.port.Inscriptions;
import ca.vinaitsolution.vinasign.organisation.domain.Inscription;
import ca.vinaitsolution.vinasign.organisation.domain.Inscription.Politique;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * VS-171 — l'organisation inscrite porte, dans son événement, son nom et l'administrateur de la plateforme qui l'a
 * validée : il devient le demandeur de son cachet, et l'approbation exige un opérateur distinct.
 */
class InscriptionValidateurTest {

    private static final Instant T = Instant.parse("2026-12-01T00:00:00Z");
    private static final Politique PRODUCTION = new Politique(true, true);

    @Test
    @SuppressWarnings("unchecked")
    void la_validation_publie_le_nom_et_le_validateur() {
        Inscription aValider = Inscription.demander(UUID.randomUUID(), new Inscription.Demande("Clinique Nord", "ana@exemple.ca", "exemple.ca", "fr",
                "e".repeat(64), T.plusSeconds(3600), "vinasign-defi"), PRODUCTION, T).confirmerCourriel(PRODUCTION, T).prouverDomaine(true, PRODUCTION, T);
        Inscriptions inscriptions = mock(Inscriptions.class);
        when(inscriptions.parId(aValider.id())).thenReturn(Optional.of(aValider));
        ExecutionOrganisation execution = mock(ExecutionOrganisation.class);
        when(execution.pour(any(), anyString(), any())).thenAnswer(i -> ((Supplier<Object>) i.getArgument(2)).get());
        PublicationEvenements publication = mock(PublicationEvenements.class);
        InscrireOrganisation i = new InscrireOrganisation(new InscrireOrganisation.Ports(inscriptions, null, execution, publication),
                new InscrireOrganisation.Outils(UUID::randomUUID, new SecureRandom(), Clock.fixed(T, ZoneOffset.UTC)), mock(AdministrerOrganisations.class),
                new InscrireOrganisation.Reglages(PRODUCTION, Duration.ofHours(24), "https://portail"));

        assertEquals("acceptee", i.valider(aValider.id(), new Acteur("admin-plateforme-7")).etape());

        ArgumentCaptor<EvenementMetier> publie = ArgumentCaptor.forClass(EvenementMetier.class);
        verify(publication).publier(publie.capture());
        assertEquals("organisation-inscrite", publie.getValue().type());
        assertEquals(Map.of("courriel", "ana@exemple.ca", "organisation", "Clinique Nord", "validateur", "admin-plateforme-7"), publie.getValue().attributs());
    }
}
