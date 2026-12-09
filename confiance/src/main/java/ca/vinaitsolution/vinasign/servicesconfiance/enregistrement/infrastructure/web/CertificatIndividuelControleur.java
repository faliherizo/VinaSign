package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.EmettreCertificatIndividuel;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.AttestationIdentite;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.EnregistrementRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Émission d'un certificat individuel éphémère sur identité vérifiée (VS-173, VS-ADR-012), sur le connecteur interne
 * seulement (mTLS) : la plateforme transmet le sujet et l'attestation de la vérification d'identité de son signataire.
 */
@RestController
public class CertificatIndividuelControleur {

    private final EmettreCertificatIndividuel emettre;

    public CertificatIndividuelControleur(EmettreCertificatIndividuel emettre) {
        this.emettre = emettre;
    }

    /** Vérification d'identité : codes du fournisseur, de la méthode et du niveau d'assurance, référence opaque, instant. */
    public record Attestation(String fournisseur, String methode, String assurance, String reference, Instant verifieeLe) {
    }

    /** @param demandePkcs10 demande PKCS#10 en DER, codée en base64 */
    public record Demande(String autorite, String profil, String sujet, String demandePkcs10, Attestation attestation, String demandeur) {
    }

    public record Delivrance(String numero, String certificat) {
    }

    @PostMapping("/interne/v1/enregistrement/certificats-individuels")
    public ResponseEntity<Delivrance> emettre(@RequestBody Demande d) {
        Attestation a = d.attestation();
        if (a == null) {
            throw new IllegalArgumentException("attestation d'identité requise");
        }
        CertificatEmis c = emettre.emettre(new EmettreCertificatIndividuel.Requete(d.autorite(), d.profil(), d.sujet(),
                Base64.getDecoder().decode(d.demandePkcs10()),
                new AttestationIdentite(a.fournisseur(), a.methode(), a.assurance(), a.reference(), a.verifieeLe()),
                new Operateur(d.demandeur())));
        return ResponseEntity.status(HttpStatus.CREATED).body(new Delivrance(c.numero(), Base64.getEncoder().encodeToString(c.der())));
    }

    @ExceptionHandler({IllegalArgumentException.class, NullPointerException.class})
    ResponseEntity<Map<String, String>> invalide(RuntimeException e) {
        return ResponseEntity.badRequest().body(Map.of("erreur", "Demande invalide : " + e.getMessage()));
    }

    @ExceptionHandler(EnregistrementRefuse.class)
    ResponseEntity<Map<String, String>> refuse(EnregistrementRefuse e) {
        return ResponseEntity.unprocessableEntity().body(Map.of("erreur", e.getMessage()));
    }
}
