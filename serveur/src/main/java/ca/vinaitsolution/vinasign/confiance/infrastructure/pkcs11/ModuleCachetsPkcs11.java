package ca.vinaitsolution.vinasign.confiance.infrastructure.pkcs11;

import ca.vinaitsolution.vinasign.confiance.application.port.ModuleCachets;
import ca.vinaitsolution.vinasign.confiance.application.port.SignatureCachets;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.InvalidParameterException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;

/**
 * Clés des cachets d'organisation dans le module de la plateforme, par PKCS#11 (VS-171) : HSM de Vina en exploitation,
 * SoftHSM2 sur un poste et en CI. Les attributs de génération (CKA_TOKEN, CKA_SENSITIVE, CKA_EXTRACTABLE=false) sont
 * imposés par le fichier de configuration SunPKCS11 ; une clé générée extractible ou non sensible est refusée.
 *
 * <p>Le magasin PKCS#11 ne retrouve une clé privée que par le certificat qui lui est associé : la clé est d'abord
 * enregistrée avec un certificat provisoire auto-signé, remplacé par le certificat délivré par l'AC Vina.
 */
public class ModuleCachetsPkcs11 implements ModuleCachets, SignatureCachets {

    private static final Duration PROVISOIRE = Duration.ofDays(1);

    private final Provider module;
    private final KeyStore jeton;
    private final Clock horloge;

    public ModuleCachetsPkcs11(Path configuration, char[] pin, Clock horloge) {
        this.horloge = horloge;
        try {
            this.module = Security.getProvider("SunPKCS11").configure(configuration.toString());
            this.jeton = KeyStore.getInstance("PKCS11", module);
            jeton.load(null, pin);
        } catch (GeneralSecurityException | IOException | InvalidParameterException e) {
            throw new IllegalStateException("Module PKCS#11 des cachets d'organisation inaccessible.", e);
        } finally {
            Arrays.fill(pin, '\0');
        }
    }

    /**
     * Une étiquette déjà présente est une reprise : la clé a été générée à un passage précédent dont le dépôt a échoué
     * (autorité injoignable). La demande est alors signée de nouveau par cette clé, jamais par une clé de remplacement.
     */
    @Override
    public synchronized byte[] demander(String etiquette, String sujet) {
        return operer("Génération de la clé du cachet refusée par le module.", () -> {
            KeyPair paire = jeton.containsAlias(etiquette) ? existante(etiquette) : generer(etiquette, sujet);
            return new JcaPKCS10CertificationRequestBuilder(new X500Name(sujet), paire.getPublic()).build(signataire(paire)).getEncoded();
        });
    }

    private KeyPair generer(String etiquette, String sujet) throws GeneralSecurityException {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("EC", module);
        generateur.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair paire = generateur.generateKeyPair();
        exigerNonExtractible(paire.getPrivate());
        jeton.setKeyEntry(etiquette, paire.getPrivate(), null, new Certificate[] {provisoire(sujet, paire, signataire(paire))});
        return paire;
    }

    private KeyPair existante(String etiquette) throws GeneralSecurityException {
        PrivateKey cle = (PrivateKey) jeton.getKey(etiquette, null);
        exigerNonExtractible(cle);
        return new KeyPair(jeton.getCertificate(etiquette).getPublicKey(), cle);
    }

    @Override
    public synchronized void installer(String etiquette, byte[] certificat) {
        operer("Installation du certificat du cachet refusée par le module.", () -> {
            if (!(jeton.getKey(etiquette, null) instanceof PrivateKey cle)) {
                throw new IllegalStateException("Aucune clé d'étiquette « " + etiquette + " » dans le module.");
            }
            X509Certificate delivre = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(certificat));
            if (!delivre.getPublicKey().equals(jeton.getCertificate(etiquette).getPublicKey())) {
                throw new IllegalStateException("Le certificat délivré ne porte pas la clé de l'étiquette « " + etiquette + " ».");
            }
            jeton.setKeyEntry(etiquette, cle, null, new Certificate[] {delivre});
            return null;
        });
    }

    /**
     * L'empreinte est déjà calculée par l'appelant : seul le mécanisme brut (CKM_ECDSA) est demandé au module, celui
     * dont le comportement est le même sur tous les modules (voir {@link SignataireEcDuModule}).
     */
    @Override
    public synchronized byte[] signerEmpreinte(String etiquette, byte[] sha256) {
        return operer("Signature par le cachet refusée par le module.", () -> {
            if (!(jeton.getKey(etiquette, null) instanceof PrivateKey cle)) {
                throw new IllegalStateException("Aucune clé d'étiquette « " + etiquette + " » dans le module.");
            }
            Signature signature = Signature.getInstance("NONEwithECDSA", module);
            signature.initSign(cle);
            signature.update(sha256);
            return signature.sign();
        });
    }

    /** Fournisseur SunPKCS11 du module, pour les clés éphémères des certificats individuels (même paquet). */
    Provider fournisseur() {
        return module;
    }

    /** Magasin du module, ouvert par le PIN. */
    KeyStore jeton() {
        return jeton;
    }

    /** Même lecture que la clé du cachet de la plateforme : le JDK n'expose CKA_SENSITIVE et CKA_EXTRACTABLE que dans la description. */
    static void exigerNonExtractible(PrivateKey cle) {
        String attributs = cle.toString();
        if (cle.getEncoded() != null || attributs.contains("not sensitive") || !attributs.contains("unextractable")) {
            throw new IllegalStateException("Clé de cachet générée extractible ou non sensible : refusée.");
        }
    }

    /** Un signataire par signature : il accumule les octets à signer. */
    private ContentSigner signataire(KeyPair paire) {
        return new SignataireEcDuModule(module, paire.getPrivate());
    }

    private X509Certificate provisoire(String sujet, KeyPair paire, ContentSigner signataire) throws GeneralSecurityException {
        Instant debut = horloge.instant();
        X500Name nom = new X500Name(sujet);
        return new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(nom, BigInteger.valueOf(debut.toEpochMilli()),
                Date.from(debut), Date.from(debut.plus(PROVISOIRE)), nom, paire.getPublic()).build(signataire));
    }

    @FunctionalInterface
    interface Operation<T> {
        T faire() throws GeneralSecurityException, IOException;
    }

    static <T> T operer(String echec, Operation<T> operation) {
        try {
            return operation.faire();
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException(echec, e);
        }
    }
}
