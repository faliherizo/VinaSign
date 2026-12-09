package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.AutoriteChargee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueCrlX509;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueX509;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.ActionsCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.EtapeScript;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.PKCSException;

/**
 * Actions de la cérémonie par la clé de la racine dans le module (VS-154) : auto-signature de la racine, signature des
 * AC subordonnées sur leur demande PKCS#10 (preuve de possession vérifiée), CRL de la racine. Chaque produit est déposé
 * en PEM dans le dossier de sortie ; le résultat consigné est son empreinte SHA-256.
 */
public final class ActionsX509Ceremonie implements ActionsCeremonie {

    /** RFC 5280 § 5.3.1 : motifs de 0 (non spécifié) à 10 (aACompromise), 7 n'étant pas attribué. */
    private static final int MOTIF_MAXIMAL = 10;
    private static final int MOTIF_NON_ATTRIBUE = 7;
    private static final Pattern FICHIER = Pattern.compile("[a-z0-9][a-z0-9.-]{0,80}");

    /**
     * @param code      code de la racine (émettrice des certificats et de la CRL)
     * @param module    module de la racine
     * @param condensat condensé des signatures (SHA-384 pour P-384)
     */
    public record Racine(String code, ModuleRacine module, String condensat) {
    }

    /** Clé et certificat de la racine : ce qui signe le procès-verbal. */
    public record Signataire(ClePkcs11 cle, X509Certificate certificat) {
    }

    private final Racine racine;
    private final Map<String, ProfilCertificat> profils;
    private final Path sortie;
    private final NumerosDeSerie numeros;
    private final Clock horloge;
    private X509Certificate certificatRacine;
    private ClePkcs11 cle;

    public ActionsX509Ceremonie(Racine racine, Map<String, ProfilCertificat> profils, Sortie sortie, Optional<X509Certificate> existant) {
        this.racine = racine;
        this.profils = Map.copyOf(profils);
        this.sortie = sortie.dossier();
        this.numeros = sortie.numeros();
        this.horloge = sortie.horloge();
        this.certificatRacine = existant.orElse(null);
    }

    /** Dossier où déposer les produits, numéros de série et horloge. */
    public record Sortie(Path dossier, NumerosDeSerie numeros, Clock horloge) {
    }

    /** Signataire du procès-verbal : la racine, une fois certifiée. */
    public Signataire signataire() {
        if (certificatRacine == null) {
            throw new CeremonieRefusee("Aucun certificat de racine pour signer le procès-verbal.");
        }
        return new Signataire(cle(), certificatRacine);
    }

    private ClePkcs11 cle() {
        if (cle == null) {
            cle = racine.module().existante();
        }
        return cle;
    }

    @Override
    public String executer(EtapeScript etape) {
        return switch (etape.nature()) {
            case MANUELLE -> "constat attesté";
            case RACINE_AUTO_SIGNEE -> autoSigner(etape);
            case AC_SUBORDONNEE_SIGNEE -> signerSubordonnee(etape);
            case CRL_RACINE_SIGNEE -> signerCrl(etape);
        };
    }

    private String autoSigner(EtapeScript etape) {
        if (certificatRacine != null) {
            throw new CeremonieRefusee("Étape " + etape.code() + " : la racine est déjà certifiée.");
        }
        Emission emission = AutoriteEmettrice.racine(profil(etape), etape.parametre("sujet"), numeros.suivant(), horloge.instant());
        KeyPair paire = racine.module().generer(etape.parametre("algorithme"), etape.parametre("parametre"));
        cle = racine.module().verifiee(paire.getPrivate());
        byte[] der = new FabriqueX509(Map.of(racine.code(), chargee(Optional.empty()))).autoSigner(racine.code(), emission,
                paire.getPublic());
        certificatRacine = x509(der);
        racine.module().enregistrer(paire.getPrivate(), certificatRacine);
        return deposer(etape, der, "CERTIFICATE");
    }

    private String signerSubordonnee(EtapeScript etape) {
        PKCS10CertificationRequest demande = lire(etape, "demande", PKCS10CertificationRequest.class);
        try {
            if (!demande.isSignatureValid(new JcaContentVerifierProviderBuilder().build(demande.getSubjectPublicKeyInfo()))) {
                throw new CeremonieRefusee("Étape " + etape.code() + " : la demande n'est pas signée par sa clé.");
            }
            PublicKey cleSujet = new JcaPEMKeyConverter().getPublicKey(demande.getSubjectPublicKeyInfo());
            FabriqueX509 fabrique = new FabriqueX509(Map.of(racine.code(), chargee(Optional.of(exigerRacine(etape)))));
            AutoriteEmettrice emettrice = fabrique.trouver(racine.code()).orElseThrow();
            Emission emission = emettrice.planifier(profil(etape), etape.parametre("sujet"), numeros.suivant(), horloge.instant());
            return deposer(etape, fabrique.emettre(racine.code(), emission, cleSujet), "CERTIFICATE");
        } catch (OperatorCreationException | PKCSException | IOException illisible) {
            throw new CeremonieRefusee("Étape " + etape.code() + " : demande de certificat illisible.");
        }
    }

    private String signerCrl(EtapeScript etape) {
        try {
            var debut = horloge.instant();
            var crl = new CrlPubliee(Long.parseLong(etape.parametre("numero")), debut, debut.plus(Duration.parse(etape.parametre("validite"))));
            var fabrique = new FabriqueCrlX509(Map.of(racine.code(), chargee(Optional.of(exigerRacine(etape)))));
            return deposer(etape, fabrique.signerCrl(racine.code(), crl, revocations(etape, debut)), "X509 CRL");
        } catch (DateTimeParseException | IllegalArgumentException invalide) {
            throw new CeremonieRefusee("Étape " + etape.code() + " : numéro ou validité de CRL invalide.");
        }
    }

    /**
     * Révocations portées par la CRL de la racine : une AC subordonnée compromise ou retirée (plan de compromission,
     * VS-206). Paramètre facultatif « revocations » : entrées « numéro-hex:motif:instant » séparées par des espaces, motif
     * au sens de RFC 5280 § 5.3.1 (7 n'est pas attribué), instant déjà passé. Une CRL est cumulative : chaque script
     * reprend les révocations des précédentes tant que le certificat révoqué n'a pas expiré.
     */
    static List<CertificatRevoque> revocations(EtapeScript etape, Instant maintenant) {
        String valeur = etape.parametres().getOrDefault("revocations", "").strip();
        if (valeur.isEmpty()) {
            return List.of();
        }
        List<CertificatRevoque> revoques = new ArrayList<>();
        for (String entree : valeur.split("\\s+")) {
            revoques.add(revocation(etape, entree, maintenant));
        }
        return revoques;
    }

    private static CertificatRevoque revocation(EtapeScript etape, String entree, Instant maintenant) {
        String[] champs = entree.split(":", 3);
        try {
            BigInteger numero = new BigInteger(champs[0], 16);
            int motif = Integer.parseInt(champs[1]);
            Instant le = Instant.parse(champs[2]);
            if (numero.signum() > 0 && motif >= 0 && motif <= MOTIF_MAXIMAL && motif != MOTIF_NON_ATTRIBUE && !le.isAfter(maintenant)) {
                return new CertificatRevoque(numero, le, motif);
            }
        } catch (ArrayIndexOutOfBoundsException | NumberFormatException | DateTimeParseException illisible) {
            // Refus ci-dessous, sans recopier la cause : l'entrée est citée telle quelle.
        }
        throw new CeremonieRefusee("Étape " + etape.code() + " : révocation « " + entree + " » invalide.");
    }

    private X509Certificate exigerRacine(EtapeScript etape) {
        if (certificatRacine == null) {
            throw new CeremonieRefusee("Étape " + etape.code() + " : la racine n'a pas encore de certificat.");
        }
        return certificatRacine;
    }

    private AutoriteChargee chargee(Optional<X509Certificate> certificat) {
        return new AutoriteChargee(cle(), certificat, racine.condensat(), Optional.empty(), Optional.empty());
    }

    private ProfilCertificat profil(EtapeScript etape) {
        ProfilCertificat profil = profils.get(etape.parametre("profil"));
        if (profil == null) {
            throw new CeremonieRefusee("Étape " + etape.code() + " : profil inconnu.");
        }
        return profil;
    }

    private static <T> T lire(EtapeScript etape, String parametre, Class<T> type) {
        try (Reader lecteur = Files.newBufferedReader(Path.of(etape.parametre(parametre)));
             PEMParser pem = new PEMParser(lecteur)) {
            Object objet = pem.readObject();
            if (!type.isInstance(objet)) {
                throw new CeremonieRefusee("Étape " + etape.code() + " : « " + parametre + " » n'est pas du type attendu.");
            }
            return type.cast(objet);
        } catch (IOException illisible) {
            throw new CeremonieRefusee("Étape " + etape.code() + " : fichier « " + parametre + " » illisible.");
        }
    }

    private String deposer(EtapeScript etape, byte[] der, String type) {
        String nom = etape.parametre("fichier");
        if (!FICHIER.matcher(nom).matches()) {
            throw new CeremonieRefusee("Étape " + etape.code() + " : nom de fichier de sortie invalide.");
        }
        String pem = "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(der)
                + "\n-----END " + type + "-----\n";
        try {
            Files.writeString(sortie.resolve(nom), pem);
        } catch (IOException echec) {
            throw new IllegalStateException("Dépôt de « " + nom + " » impossible.", echec);
        }
        return "sha256:" + HexFormat.of().formatHex(Empreintes.sha256(der));
    }

    static X509Certificate x509(byte[] der) {
        try {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
        } catch (GeneralSecurityException illisible) {
            throw new IllegalStateException("Certificat produit illisible.", illisible);
        }
    }
}
