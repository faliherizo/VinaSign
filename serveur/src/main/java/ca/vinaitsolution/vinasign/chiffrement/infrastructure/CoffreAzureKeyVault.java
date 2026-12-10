package ca.vinaitsolution.vinasign.chiffrement.infrastructure;

import ca.vinaitsolution.vinasign.chiffrement.application.port.CoffreDeCles;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationRevoquee;
import java.net.URI;
import java.util.Base64;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Coffre Azure Key Vault ou HSM géré de l'organisation (VS-133) : wrapKey et unwrapKey de l'API REST (RSA-OAEP-256), avec
 * un jeton de l'identité gérée de la plateforme, à qui l'organisation a accordé ces deux opérations. L'URI de la clé
 * vient du client : seuls les hôtes Azure configurés sont admis (pas de requête vers une adresse arbitraire). Un refus
 * du coffre (401, 403, 404, clé désactivée) vaut révocation.
 */
public class CoffreAzureKeyVault implements CoffreDeCles {

    public static final String CODE = "azure-key-vault";
    static final String VERSION_API = "7.4";
    static final String ALGORITHME = "RSA-OAEP-256";

    record Operation(String alg, String value) {
    }

    record Resultat(String kid, String value) {
    }

    private final RestClient client;
    private final Supplier<String> jeton;
    private final List<String> suffixes;
    private final boolean httpLocal;

    /**
     * @param suffixes  suffixes d'hôte admis (ex. {@code .vault.azure.net})
     * @param httpLocal admet aussi {@code http://127.0.0.1} : essais seulement
     */
    public CoffreAzureKeyVault(RestClient client, Supplier<String> jeton, List<String> suffixes, boolean httpLocal) {
        this.client = client;
        this.jeton = jeton;
        this.suffixes = List.copyOf(suffixes);
        this.httpLocal = httpLocal;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public void verifierUri(String uriCle) {
        URI u;
        try {
            u = URI.create(uriCle);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Adresse de clé illisible.", e);
        }
        boolean azure = "https".equals(u.getScheme()) && u.getHost() != null && suffixes.stream().anyMatch(u.getHost()::endsWith);
        boolean local = httpLocal && "http".equals(u.getScheme()) && "127.0.0.1".equals(u.getHost());
        if (!(azure || local) || u.getPath() == null || !u.getPath().startsWith("/keys/") || u.getRawQuery() != null) {
            throw new IllegalArgumentException("Adresse de clé Azure Key Vault attendue (https://<coffre>.vault.azure.net/keys/<nom>[/<version>]).");
        }
    }

    @Override
    public byte[] envelopper(String uriCle, byte[] cleDeDonnees) {
        return operation(uriCle, "wrapkey", cleDeDonnees);
    }

    @Override
    public byte[] deballer(String uriCle, byte[] enveloppee) {
        return operation(uriCle, "unwrapkey", enveloppee);
    }

    private byte[] operation(String uriCle, String nom, byte[] valeur) {
        verifierUri(uriCle);
        Resultat r;
        try {
            r = client.post().uri(URI.create(uriCle + "/" + nom + "?api-version=" + VERSION_API)).headers(h -> h.setBearerAuth(jeton.get()))
                    .contentType(MediaType.APPLICATION_JSON).body(new Operation(ALGORITHME, Base64.getUrlEncoder().withoutPadding().encodeToString(valeur)))
                    .retrieve().body(Resultat.class);
        } catch (HttpClientErrorException e) {
            throw refus(e.getStatusCode(), e);
        }
        if (r == null || r.value() == null) {
            throw new IllegalStateException("Réponse de Key Vault sans valeur.");
        }
        return Base64.getUrlDecoder().decode(r.value());
    }

    /** 400 (clé désactivée, opération refusée), 401, 403, 404 : le coffre refuse ; toute autre erreur reste une panne. */
    private static RuntimeException refus(HttpStatusCode statut, HttpClientErrorException e) {
        return List.of(400, 401, 403, 404).contains(statut.value()) ? new CleOrganisationRevoquee() : e;
    }
}
