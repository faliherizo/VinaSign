package ca.vinaitsolution.vinasign.organisation;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.organisation.application.AdresseSignataireParSousDomaine;
import ca.vinaitsolution.vinasign.organisation.application.port.Marques;
import ca.vinaitsolution.vinasign.organisation.domain.Marque;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Adresse du signataire par sous-domaine de marque (VS-123). */
class AdresseSignataireTest {

    private static final UUID AVEC = UUID.randomUUID();
    private static final UUID SANS_SOUS_DOMAINE = UUID.randomUUID();
    private static final UUID SANS_MARQUE = UUID.randomUUID();
    private static final String COMMUNE = "https://signer.exemple.ca";

    private final Marques marques = new Marques() {
        private final Map<UUID, Marque> parOrganisation = Map.of(
                AVEC, new Marque("Nord", "#0b5394", null, "clinique-nord"),
                SANS_SOUS_DOMAINE, new Marque("Sud", "#0b5394", null, null));

        @Override
        public void enregistrer(UUID organisation, Marque marque, Instant le) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Marque> de(UUID organisation) {
            return Optional.ofNullable(parOrganisation.get(organisation));
        }
    };

    @Test
    void le_sous_domaine_de_marque_remplace_l_adresse_commune_quand_la_plateforme_en_sert() {
        AdresseSignataireParSousDomaine a = new AdresseSignataireParSousDomaine(marques, COMMUNE + "/", "https://{sous-domaine}.signer.exemple.ca/");
        assertEquals("https://clinique-nord.signer.exemple.ca", a.de(AVEC));
        assertEquals(COMMUNE, a.de(SANS_SOUS_DOMAINE), "marque sans sous-domaine");
        assertEquals(COMMUNE, a.de(SANS_MARQUE), "organisation sans marque");
        assertEquals(Set.of(COMMUNE, "https://clinique-nord.signer.exemple.ca"), a.origines(AVEC));
        assertEquals(Set.of(COMMUNE), a.origines(SANS_MARQUE));
    }

    @Test
    void sans_modele_chaque_organisation_recoit_l_adresse_commune_sans_lire_sa_marque() {
        Marques jamais = new Marques() {
            @Override
            public void enregistrer(UUID organisation, Marque marque, Instant le) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<Marque> de(UUID organisation) {
                throw new AssertionError("la marque ne doit pas être lue sans modèle d'adresse");
            }
        };
        assertEquals(COMMUNE, new AdresseSignataireParSousDomaine(jamais, COMMUNE, "").de(AVEC));
        assertEquals(COMMUNE, new AdresseSignataireParSousDomaine(jamais, COMMUNE, null).de(AVEC));
        assertEquals(COMMUNE, new AdresseSignataireParSousDomaine(jamais, COMMUNE, "   ").de(AVEC));
    }

    @Test
    void un_modele_local_avec_port_est_admis() {
        assertEquals("http://clinique-nord.localhost:4301",
                new AdresseSignataireParSousDomaine(marques, COMMUNE, "http://{sous-domaine}.localhost:4301").de(AVEC));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://signer.exemple.ca", "https://signer.{sous-domaine}.exemple.ca", "https://{sous-domaine}.exemple.ca/chemin",
            "ftp://{sous-domaine}.exemple.ca", "https://{sous-domaine}.exemple.ca@attaquant.ca"})
    void un_modele_qui_ne_place_pas_le_sous_domaine_en_tete_de_l_hote_est_refuse_au_demarrage(String modele) {
        assertThrows(IllegalArgumentException.class, () -> new AdresseSignataireParSousDomaine(marques, COMMUNE, modele));
    }
}
