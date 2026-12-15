package ca.vinaitsolution.vinasign.signature.infrastructure;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.signature.domain.AlgorithmeSignature;
import ca.vinaitsolution.vinasign.signature.infrastructure.SignatureConfiguration.CachetProprietes;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SignatureConfigurationTest {

    private final SignatureConfiguration configuration = new SignatureConfiguration();

    @Test
    void un_magasin_pkcs12_est_refuse_en_production_et_accepte_ailleurs(@TempDir Path dossier) {
        String magasin = Certificats.magasin(dossier, "RSA", "essai".toCharArray()).toString();
        assertThrows(IllegalStateException.class,
                () -> configuration.cleDeSignature(new CachetProprietes("production", "pkcs12", null, null, magasin, "essai", null, null, null)));
        assertEquals(AlgorithmeSignature.RSA_SHA256,
                configuration.cleDeSignature(new CachetProprietes("bac-a-sable", "pkcs12", null, null, magasin, "essai", null, null, null)).algorithme());
        assertThrows(IllegalStateException.class,
                () -> configuration.cleDeSignature(new CachetProprietes("poste", "pkcs12", null, null, magasin, null, null, null, null)), "mot de passe requis");
    }

    @Test
    void le_fournisseur_key_vault_ouvre_la_cle_du_coffre_avec_sa_chaine() throws Exception {
        var paire = Certificats.paire("RSA");
        var cert = Certificats.pour(paire.getPublic());
        String pem = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(cert.getEncoded()) + "\n-----END CERTIFICATE-----\n";
        var proprietes = org.mockito.Mockito.mock(com.azure.security.keyvault.keys.models.KeyProperties.class);
        var cle = org.mockito.Mockito.mock(com.azure.security.keyvault.keys.models.KeyVaultKey.class);
        org.mockito.Mockito.when(cle.getProperties()).thenReturn(proprietes);
        org.mockito.Mockito.when(cle.getKeyType()).thenReturn(com.azure.security.keyvault.keys.models.KeyType.RSA_HSM);
        var client = org.mockito.Mockito.mock(com.azure.security.keyvault.keys.cryptography.CryptographyClient.class);
        org.mockito.Mockito.when(client.getKey()).thenReturn(cle);
        org.mockito.Mockito.when(client.sign(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenAnswer(appel -> {
            // DigestInfo SHA-256 (RFC 8017 § 9.2) devant l'empreinte : ce que RS256 fait signer au coffre.
            java.security.Signature s = java.security.Signature.getInstance("NONEwithRSA");
            s.initSign(paire.getPrivate());
            s.update(java.util.HexFormat.of().parseHex("3031300d060960864801650304020105000420"));
            s.update(appel.<byte[]>getArgument(1));
            return new com.azure.security.keyvault.keys.cryptography.models.SignResult(s.sign(), appel.getArgument(0), "cle");
        });
        java.util.List<String> demandees = new java.util.ArrayList<>();
        var cachet = new SignatureConfiguration(id -> {
            demandees.add(id);
            return client;
        }).cleDeSignature(new CachetProprietes("production", "key-vault", "https://coffre.vault.azure.net/keys/cachet/1", pem, null, null, null, null, null));
        assertEquals(AlgorithmeSignature.RSA_SHA256, cachet.algorithme());
        assertEquals(java.util.List.of("https://coffre.vault.azure.net/keys/cachet/1"), demandees);
        assertEquals(cert, cachet.chaine().get(0));
    }

    @Test
    void sans_fournisseur_le_serveur_demarre_mais_ne_scelle_rien() {
        var absente = configuration.cleDeSignature(new CachetProprietes("poste", null, null, null, null, null, null, null, null));
        assertTrue(absente.chaine().isEmpty());
        assertThrows(IllegalStateException.class, () -> absente.signerEmpreinte(new byte[32]));
        assertThrows(IllegalStateException.class, absente::algorithme);
        assertFalse(new CachetProprietes("poste", "pkcs12", null, null, "m", "secret", null, null, null).toString().contains("secret"));
    }

    @Test
    void la_chaine_pem_se_lit_et_une_chaine_illisible_est_signalee() throws Exception {
        var cert = Certificats.pour(Certificats.paire("RSA").getPublic());
        String pem = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(cert.getEncoded()) + "\n-----END CERTIFICATE-----\n";
        assertEquals(cert, SignatureConfiguration.certificats(pem).get(0));
        assertTrue(SignatureConfiguration.certificats(" ").isEmpty());
        assertTrue(SignatureConfiguration.certificats(null).isEmpty());
        assertThrows(IllegalStateException.class, () -> SignatureConfiguration.certificats("-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----"));
    }

    @Test
    void le_fournisseur_key_vault_exige_un_identifiant_de_cle_valide() {
        assertThrows(IllegalArgumentException.class,
                () -> configuration.cleDeSignature(new CachetProprietes("production", "key-vault", "pas-une-url", null, null, null, null, null, null)));
    }

    @Test
    void le_fournisseur_pkcs11_ouvre_la_cle_du_module_y_compris_en_production() throws Exception {
        var jeton = new ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm("EC", false);
        String pem = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(jeton.certificat.getEncoded())
                + "\n-----END CERTIFICATE-----\n";
        var cle = configuration.cleDeSignature(new CachetProprietes("production", "pkcs11", null, pem, null,
                ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm.PIN, null, jeton.configuration.toString(), jeton.etiquette));
        assertEquals(AlgorithmeSignature.ECDSA_SHA256, cle.algorithme());
        assertTrue(cle.toString().startsWith("ClePkcs11["));
    }

    /** VS-171 : sans les services de confiance, le registre des fournisseurs seul ; avec eux, le cachet propre d'abord. */
    @Test
    void les_cachets_propres_ne_s_ajoutent_au_registre_qu_avec_les_services_de_confiance() {
        var organisation = new ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation(java.util.UUID.randomUUID());
        var plateforme = org.mockito.Mockito.mock(ca.vinaitsolution.vinasign.signature.application.port.Cachet.class);
        var registre = new CachetsParFournisseur(java.util.Map.of("vina", plateforme), o -> "vina");
        var adaptateurs = new SignatureConfiguration.AdaptateursProprietes("vina", java.util.Map.of());
        var proprietes = new CachetProprietes("poste", null, null, null, null, null, null, null, null);
        var horloge = java.time.Clock.systemUTC();
        org.springframework.beans.factory.support.StaticListableBeanFactory sans = new org.springframework.beans.factory.support.StaticListableBeanFactory();

        assertSame(registre, configuration.cachetsDesOrganisations(registre, sans.getBeanProvider(
                ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis.class), o -> "vina", adaptateurs, proprietes, horloge));

        var certificat = Certificats.pour(Certificats.paire("EC").getPublic());
        ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis.CachetEmis sien = new ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis.CachetEmis() {
            @Override
            public byte[] signerEmpreinte(byte[] sha256) {
                return new byte[0];
            }

            @Override
            public java.util.List<java.security.cert.X509Certificate> chaine() {
                return java.util.List.of(certificat);
            }
        };
        org.springframework.beans.factory.support.StaticListableBeanFactory avec = new org.springframework.beans.factory.support.StaticListableBeanFactory();
        avec.addBean("cachetsEmis", (ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis) o -> java.util.Optional.of(sien));
        var cachets = configuration.cachetsDesOrganisations(registre, avec.getBeanProvider(ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis.class),
                o -> "vina", adaptateurs, proprietes, horloge);

        assertInstanceOf(CachetsPropresDesOrganisations.class, cachets);
        assertEquals(certificat.getSubjectX500Principal().getName(), cachets.de(organisation).titulaire(), "cachet PAdES sur la clé de l'organisation");
    }
}
