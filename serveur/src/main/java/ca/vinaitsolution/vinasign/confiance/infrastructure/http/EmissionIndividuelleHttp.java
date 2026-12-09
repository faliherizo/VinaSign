package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import ca.vinaitsolution.vinasign.confiance.application.port.EmissionCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;
import java.util.Base64;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Émission individuelle des services de confiance (VS-173), sur leur connecteur interne en mTLS. L'AC, le profil et la
 * référence de la plateforme comme demandeur sont des réglages. Un refus (attestation périmée, niveau non accepté) remonte
 * comme une erreur HTTP du client.
 */
public class EmissionIndividuelleHttp implements EmissionCertificatIndividuel {

    private static final String CHEMIN = "/interne/v1/enregistrement/certificats-individuels";

    /** AC émettrice, profil du certificat individuel et identifiant opaque de la plateforme chez l'autorité. */
    public record Profil(String autorite, String profil, String demandeur) {
    }

    /** Instant en ISO-8601 : la forme ne dépend pas du réglage Jackson du client. */
    record Attestation(String fournisseur, String methode, String assurance, String reference, String verifieeLe) {
    }

    record Demande(String autorite, String profil, String sujet, String demandePkcs10, Attestation attestation, String demandeur) {
    }

    record Delivrance(String numero, String certificat) {
    }

    private final RestClient client;
    private final Profil profil;

    public EmissionIndividuelleHttp(RestClient client, Profil profil) {
        this.client = client;
        this.profil = profil;
    }

    @Override
    public byte[] emettre(String sujet, byte[] demandePkcs10, AttestationIdentite a) {
        Delivrance d = client.post().uri(CHEMIN).contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON).body(new Demande(profil.autorite(), profil.profil(), sujet,
                Base64.getEncoder().encodeToString(demandePkcs10),
                new Attestation(a.fournisseur(), a.methode(), a.assurance(), a.reference(), a.verifieeLe().toString()), profil.demandeur()))
                .retrieve().body(Delivrance.class);
        if (d == null || d.certificat() == null) {
            throw new IllegalStateException("Réponse de l'émission individuelle sans certificat.");
        }
        return Base64.getDecoder().decode(d.certificat());
    }
}
