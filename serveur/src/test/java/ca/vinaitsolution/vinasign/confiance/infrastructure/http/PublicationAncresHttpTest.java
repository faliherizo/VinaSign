package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import ca.vinaitsolution.vinasign.support.ServiceConfianceDEssai;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** VS-175 — lecture des ancres sur le connecteur public des services de confiance, liens vers l'adresse publique. */
class PublicationAncresHttpTest {

    private static ServiceConfianceDEssai service;

    @BeforeAll
    static void demarrer() throws Exception {
        service = new ServiceConfianceDEssai();
    }

    @AfterAll
    static void arreter() {
        service.close();
    }

    @BeforeEach
    void nominal() {
        service.panne(false);
        service.sansInventaire(false);
        service.empreintes(null);
    }

    @Test
    void un_code_qui_composerait_une_autre_adresse_ou_une_reponse_incomplete_rend_le_service_illisible() {
        String ac = "[{\"code\":\"%s\",\"sujet\":\"CN=X\",\"empreinteSha256\":\"%s\",\"fin\":\"2036-12-18T00:00:00Z\"}]";
        for (String reponse : new String[] {ac.formatted("../admin", ServiceConfianceDEssai.EMPREINTE_RACINE),
                ac.formatted("x?y=1", ServiceConfianceDEssai.EMPREINTE_RACINE), ac.formatted("racine", "pas-une-empreinte"),
                "[{\"code\":\"racine\",\"sujet\":\"CN=X\",\"empreinteSha256\":\"" + ServiceConfianceDEssai.EMPREINTE_RACINE + "\"}]",
                "null"}) {
            service.empreintes(reponse);
            assertThrows(IllegalStateException.class, () -> adaptateur("https://pki.exemple.ca").lire(), reponse);
        }
    }

    @Test
    void un_sujet_sans_nom_commun_est_nomme_par_son_code_et_une_taille_absente_reste_absente() {
        service.empreintes("[{\"code\":\"racine\",\"sujet\":\"O=Vina\",\"empreinteSha256\":\"" + ServiceConfianceDEssai.EMPREINTE_RACINE.toUpperCase()
                + "\",\"fin\":\"2046-12-18T00:00:00Z\"}]");
        AncresPubliees.Certificat c = adaptateur("https://pki.exemple.ca").lire().orElseThrow().certificats().get(0);
        assertEquals("racine", c.nom());
        assertEquals(ServiceConfianceDEssai.EMPREINTE_RACINE, c.empreinteSha256(), "normalisée en minuscules");
        assertEquals(OptionalLong.empty(), c.fichier().taille());
    }

    private static PublicationAncresHttp adaptateur(String adressePublique) {
        return new PublicationAncresHttp(RestClient.builder().baseUrl(service.adresse().toString()).build(), URI.create(adressePublique));
    }

    @Test
    void les_certificats_les_crl_et_les_politiques_sont_lus_avec_des_liens_vers_l_adresse_publique() throws Exception {
        AncresPubliees a = adaptateur("https://pki.exemple.ca/").lire().orElseThrow();

        assertEquals(2, a.certificats().size());
        AncresPubliees.Certificat racine = a.certificats().get(0);
        assertEquals("racine", racine.code().valeur());
        assertEquals("Racine VinaSign ESSAI", racine.nom(), "le nom commun du sujet");
        assertEquals(ServiceConfianceDEssai.EMPREINTE_RACINE, racine.empreinteSha256());
        assertEquals(Instant.parse("2046-12-18T00:00:00Z"), racine.fin());
        assertEquals(URI.create("https://pki.exemple.ca/ac/racine.cer"), racine.fichier().adresse());
        assertEquals(OptionalLong.of(512), racine.fichier().taille());

        assertEquals(1, a.revocations().size(), "la racine hors ligne ne sert pas de CRL ici");
        AncresPubliees.Revocation crl = a.revocations().get(0);
        assertEquals("signatures", crl.autorite().valeur());
        assertEquals(Optional.of(service.prochaineMiseAJour()), crl.prochaineMiseAJour(), "lue dans la CRL elle-même");
        assertEquals(URI.create("https://pki.exemple.ca/crl/signatures.crl"), crl.fichier().adresse());
        assertEquals(OptionalLong.of(service.tailleCrl()), crl.fichier().taille());

        assertEquals(2, a.politiques().size());
        AncresPubliees.Politique pc = a.politiques().get(0);
        assertEquals("pc-icp-vina", pc.code().valeur());
        assertEquals(Optional.of("1.0"), pc.version());
        assertEquals(Optional.of(LocalDate.of(2027, 5, 28)), pc.date());
        assertEquals(URI.create("https://pki.exemple.ca/politiques/pc-icp-vina.pdf"), pc.fichier().adresse());
        assertEquals(Optional.empty(), a.politiques().get(1).version(), "sans manifeste : ni version ni date");
        assertEquals(Optional.empty(), a.politiques().get(1).date());
    }

    @Test
    void un_service_anterieur_a_l_inventaire_des_politiques_n_en_liste_aucune() {
        service.sansInventaire(true);
        AncresPubliees a = adaptateur("https://pki.exemple.ca").lire().orElseThrow();
        assertTrue(a.politiques().isEmpty());
        assertEquals(2, a.certificats().size());
    }

    @Test
    void un_service_en_panne_ou_injoignable_est_une_indisponibilite() {
        service.panne(true);
        assertThrows(IllegalStateException.class, () -> adaptateur("https://pki.exemple.ca").lire());
        PublicationAncresHttp injoignable = new PublicationAncresHttp(RestClient.builder().baseUrl("http://127.0.0.1:9").build(),
                URI.create("https://pki.exemple.ca"));
        assertThrows(IllegalStateException.class, injoignable::lire);
    }

    @Test
    void le_nom_commun_est_le_plus_specifique_du_sujet_et_absent_sinon() {
        assertEquals(Optional.of("AC Signatures"), PublicationAncresHttp.nomCommun("CN=AC Signatures,O=Vina,C=CA"));
        assertEquals(Optional.of("Feuille"), PublicationAncresHttp.nomCommun("CN=Feuille,CN=Parent,C=CA"));
        assertEquals(Optional.empty(), PublicationAncresHttp.nomCommun("O=Vina,C=CA"));
        assertEquals(Optional.empty(), PublicationAncresHttp.nomCommun("pas un nom distinctif"));
        assertEquals(Optional.empty(), PublicationAncresHttp.nomCommun(null));
    }

    @Test
    void une_crl_illisible_est_refusee() {
        assertThrows(IllegalArgumentException.class, () -> PublicationAncresHttp.prochaineMiseAJour(new byte[] {1, 2, 3}));
    }
}
