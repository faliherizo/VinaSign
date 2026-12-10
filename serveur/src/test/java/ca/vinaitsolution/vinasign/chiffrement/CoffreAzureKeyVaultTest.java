package ca.vinaitsolution.vinasign.chiffrement;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationRevoquee;
import ca.vinaitsolution.vinasign.chiffrement.infrastructure.CoffreAzureKeyVault;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** VS-133 — Key Vault : URI admises seulement, jeton porteur, refus du coffre = révocation, panne = panne. */
class CoffreAzureKeyVaultTest {

    private HttpServer serveur;
    private final AtomicReference<String> reponse = new AtomicReference<>("{\"value\":\"AQID\"}");
    private final AtomicReference<Integer> statut = new AtomicReference<>(200);
    private final AtomicReference<String> recu = new AtomicReference<>();

    @BeforeEach
    void demarrer() throws Exception {
        serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serveur.createContext("/keys/", x -> {
            recu.set(x.getRequestURI() + " " + x.getRequestHeaders().getFirst("Authorization") + " "
                    + new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] corps = reponse.get().getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().set("Content-Type", "application/json");
            x.sendResponseHeaders(statut.get(), corps.length);
            x.getResponseBody().write(corps);
            x.close();
        });
        serveur.start();
    }

    @AfterEach
    void arreter() {
        serveur.stop(0);
    }

    private String uri() {
        return "http://127.0.0.1:" + serveur.getAddress().getPort() + "/keys/cle";
    }

    private CoffreAzureKeyVault coffre() {
        return new CoffreAzureKeyVault(RestClient.create(), () -> "jeton", List.of(".vault.azure.net"), true);
    }

    @Test
    void envelopper_appelle_wrapkey_avec_le_jeton_et_rend_la_valeur() {
        assertEquals("azure-key-vault", coffre().code());
        assertArrayEquals(new byte[] {1, 2, 3}, coffre().envelopper(uri(), new byte[] {9}));
        assertTrue(recu.get().startsWith("/keys/cle/wrapkey?api-version=7.4 Bearer jeton"), recu.get());
        assertTrue(recu.get().contains("\"alg\":\"RSA-OAEP-256\"") && recu.get().contains("\"value\":\"CQ\""), recu.get());
        assertArrayEquals(new byte[] {1, 2, 3}, coffre().deballer(uri(), new byte[] {9}));
        assertTrue(recu.get().startsWith("/keys/cle/unwrapkey"));
    }

    @Test
    void un_refus_du_coffre_vaut_revocation_une_autre_erreur_reste_une_panne() {
        for (int refus : new int[] {400, 401, 403, 404}) {
            statut.set(refus);
            assertThrows(CleOrganisationRevoquee.class, () -> coffre().deballer(uri(), new byte[] {1}), "statut " + refus);
        }
        statut.set(409);
        assertThrows(HttpClientErrorException.class, () -> coffre().deballer(uri(), new byte[] {1}));
        statut.set(200);
        reponse.set("{}");
        assertThrows(IllegalStateException.class, () -> coffre().deballer(uri(), new byte[] {1}));
    }

    @Test
    void seules_les_cles_des_hotes_azure_configures_sont_admises() {
        CoffreAzureKeyVault production = new CoffreAzureKeyVault(RestClient.create(), () -> "jeton", List.of(".vault.azure.net"), false);
        production.verifierUri("https://coffre.vault.azure.net/keys/cle/abc");
        for (String refusee : List.of(uri(), "https://exemple.com/keys/cle", "http://coffre.vault.azure.net/keys/cle",
                "https://coffre.vault.azure.net/secrets/cle", "https://coffre.vault.azure.net/keys/cle?x=1", "https://coffre.vault.azure.net",
                "::pas une uri", "mailto:x@vault.azure.net")) {
            assertThrows(IllegalArgumentException.class, () -> production.verifierUri(refusee), refusee);
        }
        assertThrows(IllegalArgumentException.class, () -> production.envelopper("https://exemple.com/keys/cle", new byte[1]));
        coffre().verifierUri(uri());
    }
}
