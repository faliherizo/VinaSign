package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import ca.vinaitsolution.vinasign.confiance.application.port.PublicationAncres;
import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import ca.vinaitsolution.vinasign.confiance.domain.CodePublication;
import ca.vinaitsolution.vinasign.confiance.domain.FichierPublie;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.security.cert.CRLException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import javax.naming.InvalidNameException;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Ancres lues sur le connecteur <em>public</em> des services de confiance (VS-175) : les routes lues ici sont servies
 * sans authentification à tout vérificateur ; aucun certificat client n'est donc présenté, et rien de ce qui est lu n'est
 * secret. Les codes reçus sont vérifiés avant de composer une adresse.
 *
 * <p>Les liens de téléchargement désignent l'adresse publique du service de confiance, jamais un relais par la
 * plateforme : certificats et CRL sont signés, leur authenticité ne dépend pas du transport ; ces adresses sont celles
 * que portent les certificats émis (AIA, CDP) ; et la plateforme n'ouvre aucune route publique qui relaierait des
 * fichiers d'un autre service.
 */
public class PublicationAncresHttp implements PublicationAncres {

    /** Ce que rend {@code GET /ac/empreintes} ; {@code taille} est absente des services antérieurs. */
    record AcPubliee(String code, String sujet, String empreinteSha256, Instant fin, Long taille) {
    }

    /** Ce que rend {@code GET /politiques}. */
    record PolitiqueAnnoncee(String code, String version, LocalDate date, String empreinteSha256, Long taille) {
    }

    private final RestClient client;
    private final String adressePublique;

    /**
     * @param client          client du connecteur public (adresse de base configurée, délais bornés)
     * @param adressePublique base des liens offerts aux navigateurs, ex. {@code https://pki.vinaitsolution.ca}
     */
    public PublicationAncresHttp(RestClient client, URI adressePublique) {
        this.client = client;
        String base = adressePublique.toString();
        this.adressePublique = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    @Override
    public Optional<AncresPubliees> lire() {
        try {
            List<AcPubliee> acs = client.get().uri("/ac/empreintes").accept(MediaType.APPLICATION_JSON).retrieve()
                    .body(new ParameterizedTypeReference<List<AcPubliee>>() { });
            List<AncresPubliees.Certificat> certificats = acs.stream().map(this::certificat).toList();
            List<AncresPubliees.Revocation> revocations = certificats.stream()
                    .flatMap(c -> revocation(c.code()).stream()).toList();
            return Optional.of(new AncresPubliees(certificats, revocations, politiques()));
        } catch (RestClientException | IllegalArgumentException | NullPointerException e) {
            // Réseau, code ou empreinte refusés, champ absent de la réponse distante : le service est illisible, pas la page.
            throw new IllegalStateException("Ancres de confiance illisibles sur le service de confiance.", e);
        }
    }

    private AncresPubliees.Certificat certificat(AcPubliee ac) {
        CodePublication code = new CodePublication(ac.code());
        return new AncresPubliees.Certificat(code, nomCommun(ac.sujet()).orElse(code.valeur()), ac.empreinteSha256(), ac.fin(),
                fichier("/ac/" + code + ".cer", ac.taille()));
    }

    /** CRL courante d'une AC ; une AC hors ligne (la racine) n'en sert pas ici : 404, rien à lister. */
    private Optional<AncresPubliees.Revocation> revocation(CodePublication autorite) {
        ResponseEntity<byte[]> crl = client.get().uri("/crl/{code}.crl", autorite.valeur()).retrieve()
                .onStatus(s -> s.value() == HttpStatus.NOT_FOUND.value(), (requete, reponse) -> { }).toEntity(byte[].class);
        if (crl.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            return Optional.empty();
        }
        return Optional.of(new AncresPubliees.Revocation(autorite, prochaineMiseAJour(crl.getBody()),
                fichier("/crl/" + autorite + ".crl", (long) crl.getBody().length)));
    }

    /** Un service antérieur à l'inventaire des politiques répond 404 : aucune politique listée. */
    private List<AncresPubliees.Politique> politiques() {
        ResponseEntity<List<PolitiqueAnnoncee>> reponse = client.get().uri("/politiques").accept(MediaType.APPLICATION_JSON).retrieve()
                .onStatus(s -> s.value() == HttpStatus.NOT_FOUND.value(), (requete, r) -> { })
                .toEntity(new ParameterizedTypeReference<List<PolitiqueAnnoncee>>() { });
        if (reponse.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            return List.of();
        }
        return reponse.getBody().stream().map(p -> {
            CodePublication code = new CodePublication(p.code());
            return new AncresPubliees.Politique(code, Optional.ofNullable(p.version()), Optional.ofNullable(p.date()),
                    fichier("/politiques/" + code + ".pdf", p.taille()));
        }).toList();
    }

    private FichierPublie fichier(String chemin, Long taille) {
        return new FichierPublie(URI.create(adressePublique + chemin), taille == null ? OptionalLong.empty() : OptionalLong.of(taille));
    }

    static Optional<Instant> prochaineMiseAJour(byte[] der) {
        try {
            X509CRL crl = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(der));
            return Optional.ofNullable(crl.getNextUpdate()).map(java.util.Date::toInstant);
        } catch (CertificateException | CRLException illisible) {
            throw new IllegalArgumentException("CRL publiée illisible.", illisible);
        }
    }

    /** Nom commun (CN) du sujet RFC 2253 ; absent si le sujet n'en a pas ou est illisible. */
    static Optional<String> nomCommun(String sujet) {
        if (sujet == null) {
            return Optional.empty();
        }
        try {
            return new LdapName(sujet).getRdns().stream().filter(r -> "CN".equalsIgnoreCase(r.getType()))
                    .map(Rdn::getValue).map(String::valueOf).reduce((premier, dernier) -> dernier);
        } catch (InvalidNameException illisible) {
            return Optional.empty();
        }
    }
}
