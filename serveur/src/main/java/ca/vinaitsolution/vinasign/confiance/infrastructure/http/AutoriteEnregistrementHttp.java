package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import ca.vinaitsolution.vinasign.confiance.application.port.AutoriteEnregistrement;
import ca.vinaitsolution.vinasign.confiance.application.port.DecisionsEnregistrement;
import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import java.io.ByteArrayInputStream;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Autorité d'enregistrement des services de confiance (VS-172), sur leur connecteur interne : le client HTTP porte le
 * certificat client de la plateforme (paquet SSL de la configuration). L'AC émettrice et le profil du cachet sont des
 * réglages, jamais des constantes.
 *
 * <p>L'autorité n'accepte pour opérateur qu'un identifiant {@code [a-z0-9][a-z0-9.-]{0,79}} : une référence d'acteur
 * conforme est transmise telle quelle, une autre l'est par son empreinte — toujours la même pour un même acteur, ce qui
 * préserve la règle des deux personnes sans transmettre de renseignement personnel.
 */
public class AutoriteEnregistrementHttp implements AutoriteEnregistrement, DecisionsEnregistrement {

    private static final Pattern OPERATEUR = Pattern.compile("[a-z0-9][a-z0-9.-]{0,79}");
    private static final String DEMANDES = "/interne/v1/enregistrement/demandes";
    private static final String MOTIFS = "/interne/v1/enregistrement/motifs-refus";

    /** AC émettrice et profil des cachets d'organisation, chez l'autorité. */
    public record Profil(String autorite, String profil) {
    }

    record Depot(String autorite, String profil, String sujet, String demandePkcs10, String demandeur) {
    }

    record Delivrance(String numero, String certificat) {
    }

    record Vue(UUID id, String etat, String motif, Delivrance certificat) {
    }

    record Approbation(String approbateur) {
    }

    record Refus(String approbateur, String motif) {
    }

    private final RestClient client;
    private final Profil profil;

    public AutoriteEnregistrementHttp(RestClient client, Profil profil) {
        this.client = client;
        this.profil = profil;
    }

    @Override
    public UUID deposer(String sujet, byte[] demandePkcs10, String demandeur) {
        Vue vue = client.post().uri(DEMANDES).body(new Depot(profil.autorite(), profil.profil(), sujet,
                Base64.getEncoder().encodeToString(demandePkcs10), operateur(demandeur))).retrieve().body(Vue.class);
        return lue(vue).id();
    }

    @Override
    public Avis consulter(UUID demande) {
        Vue vue = lue(client.get().uri(DEMANDES + "/{id}", demande).retrieve().body(Vue.class));
        return switch (vue.etat()) {
            case "en-attente" -> new EnAttente();
            case "refusee" -> new Refusee(vue.motif());
            case "approuvee" -> new Approuvee(certificat(vue.certificat()));
            default -> throw new IllegalStateException("État de demande inconnu de la plateforme : " + vue.etat() + ".");
        };
    }

    @Override
    public void approuver(UUID demande, String approbateur) {
        decider(() -> client.post().uri(DEMANDES + "/{id}/approbation", demande).contentType(MediaType.APPLICATION_JSON)
                .body(new Approbation(operateur(approbateur))).retrieve().toBodilessEntity());
    }

    @Override
    public void refuser(UUID demande, String approbateur, String motif) {
        decider(() -> client.post().uri(DEMANDES + "/{id}/refus", demande).contentType(MediaType.APPLICATION_JSON)
                .body(new Refus(operateur(approbateur), motif)).retrieve().toBodilessEntity());
    }

    @Override
    public List<MotifRefus> motifs() {
        List<MotifRefus> motifs = client.get().uri(MOTIFS).accept(MediaType.APPLICATION_JSON).retrieve()
                .body(new ParameterizedTypeReference<List<MotifRefus>>() { });
        return motifs == null ? List.of() : motifs;
    }

    /** Les refus de l'autorité deviennent des erreurs métier ; une panne reste une panne. */
    static void decider(Runnable envoi) {
        try {
            envoi.run();
        } catch (HttpClientErrorException e) {
            throw switch (e.getStatusCode().value()) {
                case 400, 422 -> DecisionCachetRefusee.motifInconnu();
                case 403 -> DecisionCachetRefusee.approbateurNonDistinct();
                case 404 -> DecisionCachetRefusee.sansDemandeEnAttente();
                case 409 -> DecisionCachetRefusee.dejaDecidee();
                default -> e;
            };
        }
    }

    static String operateur(String reference) {
        return OPERATEUR.matcher(reference).matches() ? reference : "acteur-" + Condensats.sha256Hex(reference).substring(0, 40);
    }

    static Vue lue(Vue vue) {
        if (vue == null || vue.id() == null || vue.etat() == null) {
            throw new IllegalStateException("Réponse de l'autorité d'enregistrement incomplète.");
        }
        return vue;
    }

    static CertificatCachet certificat(Delivrance delivrance) {
        if (delivrance == null || delivrance.certificat() == null) {
            throw new IllegalStateException("Demande approuvée sans certificat délivré.");
        }
        byte[] der = Base64.getDecoder().decode(delivrance.certificat());
        try {
            X509Certificate x509 = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
            return new CertificatCachet(x509.getSerialNumber().toString(16), der, x509.getNotAfter().toInstant());
        } catch (CertificateException illisible) {
            throw new IllegalStateException("Certificat délivré illisible.", illisible);
        }
    }
}
