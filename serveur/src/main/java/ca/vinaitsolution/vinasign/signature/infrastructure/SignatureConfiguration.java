package ca.vinaitsolution.vinasign.signature.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.commun.application.port.AncresDeConfiance;
import ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis;
import ca.vinaitsolution.vinasign.commun.application.port.FournisseursDeConfiance;
import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.commun.application.port.JournalAudit;
import ca.vinaitsolution.vinasign.commun.application.port.OrganisationCourante;
import ca.vinaitsolution.vinasign.signature.application.SignerEmpreinte;
import ca.vinaitsolution.vinasign.signature.application.VerifierDocument;
import ca.vinaitsolution.vinasign.signature.infrastructure.verification.VerificateurPades;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import ca.vinaitsolution.vinasign.signature.application.port.CachetsDesOrganisations;
import ca.vinaitsolution.vinasign.signature.application.port.CleDeSignature;
import ca.vinaitsolution.vinasign.signature.infrastructure.pades.CachetPades;
import java.time.Clock;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.CleKeyVault;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs11;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs12;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Clé de cachet (VS-031) : le fournisseur est une configuration. {@code pkcs11} : HSM de Vina (VS-152, VS-ADR-010) ;
 * {@code key-vault} : coffre infonuagique, option d'un client qui l'exige ; {@code pkcs12} sur un poste ou un bac à
 * sable seulement, refusé quand l'environnement déclaré est la production.
 */
@Configuration
@EnableConfigurationProperties({SignatureConfiguration.CachetProprietes.class, SignatureConfiguration.AdaptateursProprietes.class})
public class SignatureConfiguration {

    /**
     * @param environnement environnement de déploiement (integration, preproduction, production, bac-a-sable, poste)
     * @param fournisseur   pkcs11, key-vault ou pkcs12 ; vide : aucune clé (le serveur démarre sans pouvoir sceller)
     * @param cleKeyVault   identifiant de la clé dans Key Vault (URL, version comprise)
     * @param chainePem     certificat du cachet puis intermédiaires, en PEM (émis par l'AC partenaire)
     * @param magasin       magasin PKCS#12 (poste, bac à sable)
     * @param motDePasse    mot de passe du magasin PKCS#12, ou PIN du module PKCS#11
     * @param urlHorodatage autorité d'horodatage RFC 3161 ; vide : PAdES-B-B
     * @param modulePkcs11  fichier de configuration SunPKCS11 (bibliothèque du module, emplacement)
     * @param etiquette     étiquette de la clé dans le module PKCS#11
     */
    @ConfigurationProperties("vinasign.cachet")
    public record CachetProprietes(String environnement, String fournisseur, String cleKeyVault, String chainePem, String magasin,
                                   String motDePasse, String urlHorodatage, String modulePkcs11, String etiquette) {

        @Override
        public String toString() {
            return "CachetProprietes[environnement=" + environnement + ", fournisseur=" + fournisseur + "]";
        }
    }

    /**
     * Adaptateurs de fournisseur de confiance (VS-157) : {@code plateforme} est le code de l'adaptateur servi par le
     * cachet de la plateforme (VinaSign Trust) ; {@code horodatage} associe à chaque adaptateur tiers ses autorités
     * d'horodatage, avec la même clé de cachet. Les fournisseurs eux-mêmes sont au référentiel {@code fournisseur-confiance}.
     */
    @ConfigurationProperties("vinasign.confiance.fournisseurs")
    public record AdaptateursProprietes(String plateforme, Map<String, String> horodatage) {

        public AdaptateursProprietes {
            horodatage = horodatage == null ? Map.of() : Map.copyOf(horodatage);
        }
    }

    static final String PRODUCTION = "production";

    /** Client du coffre pour un identifiant de clé : identité gérée en exploitation, remplaçable en test. */
    private final java.util.function.Function<String, com.azure.security.keyvault.keys.cryptography.CryptographyClient> coffre;

    public SignatureConfiguration() {
        this(ca.vinaitsolution.vinasign.commun.infrastructure.IdentiteAzure::cryptographie);
    }

    SignatureConfiguration(java.util.function.Function<String, com.azure.security.keyvault.keys.cryptography.CryptographyClient> coffre) {
        this.coffre = coffre;
    }

    @Bean
    CleDeSignature cleDeSignature(CachetProprietes p) {
        String fournisseur = p.fournisseur() == null ? "" : p.fournisseur();
        return switch (fournisseur) {
            case "pkcs11" -> new ClePkcs11(Path.of(p.modulePkcs11()), p.motDePasse() == null ? new char[0] : p.motDePasse().toCharArray(),
                    p.etiquette(), certificats(p.chainePem()));
            case "key-vault" -> new CleKeyVault(coffre.apply(p.cleKeyVault()), certificats(p.chainePem()));
            case "pkcs12" -> pkcs12(p);
            default -> new CleAbsente();
        };
    }

    static CleDeSignature pkcs12(CachetProprietes p) {
        if (PRODUCTION.equals(p.environnement())) {
            throw new IllegalStateException("Magasin PKCS#12 refusé en production : la clé de cachet est une clé de HSM (Key Vault).");
        }
        return new ClePkcs12(Path.of(p.magasin()), p.motDePasse() == null ? new char[0] : p.motDePasse().toCharArray());
    }

    /** Cachet de la plateforme (VS-032) ; l'horodatage vient de la configuration (VS-033). */
    @Bean
    Cachet cachet(CleDeSignature cle, CachetProprietes p, Clock horloge) {
        return cle.chaine().isEmpty() ? new CachetIndisponible() : new CachetPades(cle, p.urlHorodatage(), horloge);
    }

    /** Un cachet par adaptateur : celui de la plateforme, puis un par adaptateur tiers configuré (VS-157). */
    @Bean
    CachetsParFournisseur cachetsParFournisseur(Cachet cachet, CleDeSignature cle, AdaptateursProprietes p, FournisseursDeConfiance fournisseurs,
                                                Clock horloge) {
        Map<String, Cachet> adaptateurs = new HashMap<>();
        p.horodatage().forEach((code, url) -> adaptateurs.put(code, cle.chaine().isEmpty() ? new CachetIndisponible() : new CachetPades(cle, url, horloge)));
        adaptateurs.put(p.plateforme(), cachet);
        return new CachetsParFournisseur(adaptateurs, fournisseurs);
    }

    /**
     * Cachets que la signature emploie (VS-171) : celui de l'organisation quand l'AC Vina le lui a émis, sinon celui du
     * fournisseur. Sans les services de confiance ({@code vinasign.confiance.cachets.actif}), le registre seul.
     */
    @Bean
    @Primary
    CachetsDesOrganisations cachetsDesOrganisations(CachetsParFournisseur parFournisseur, ObjectProvider<CachetsEmis> emis,
                                                    FournisseursDeConfiance fournisseurs, AdaptateursProprietes a, CachetProprietes p,
                                                    Clock horloge) {
        CachetsEmis propres = emis.getIfAvailable();
        if (propres == null) {
            return parFournisseur;
        }
        return new CachetsPropresDesOrganisations(parFournisseur, fournisseurs,
                new CachetsPropresDesOrganisations.Propres(propres, a.plateforme(), cle -> new CachetPades(cle, p.urlHorodatage(), horloge)));
    }

    @Bean
    SignerEmpreinte signerEmpreinte(CachetsDesOrganisations cachet, OrganisationCourante organisation, ActeurCourant acteur, JournalAudit audit,
                                    GenerateurIdentifiant identifiants, Clock horloge) {
        return new SignerEmpreinte(cachet, organisation, acteur, audit, identifiants, horloge);
    }

    /** Signature PAdES personnelle du signataire (VS-130), horodatée par les autorités du cachet de la plateforme. */
    @Bean
    ca.vinaitsolution.vinasign.commun.application.port.SignaturePersonnelle signaturePersonnelle(
            ca.vinaitsolution.vinasign.commun.application.port.IdentitesVerifiees identites,
            ca.vinaitsolution.vinasign.commun.application.port.CertificatsIndividuels certificats, CachetProprietes p, Clock horloge) {
        return new ca.vinaitsolution.vinasign.signature.infrastructure.pades.SignaturePersonnellePades(identites, certificats, p.urlHorodatage(), horloge);
    }

    /** Autorités d'horodatage de la plateforme, VinaSign Time (VS-163), pour les applications clientes (VS-165). */
    @Bean
    ca.vinaitsolution.vinasign.signature.application.port.Horodatage horodatageApplications(CachetProprietes p, Clock horloge) {
        return new ca.vinaitsolution.vinasign.signature.infrastructure.pades.HorodatageAutorites(p.urlHorodatage(), horloge);
    }

    /** Horodatage des applications clientes (VS-165), sous le quota du plan. */
    @Bean
    ca.vinaitsolution.vinasign.signature.application.HorodaterEmpreinte horodaterEmpreinte(
            ca.vinaitsolution.vinasign.signature.application.port.Horodatage horodatage,
            ca.vinaitsolution.vinasign.signature.application.port.MesureHorodatages mesure,
            ca.vinaitsolution.vinasign.commun.application.port.NomsApplications noms,
            ca.vinaitsolution.vinasign.commun.application.port.ContexteAccesCourant acces,
            ca.vinaitsolution.vinasign.commun.application.port.PlanOrganisations plans,
            ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel referentiel, Clock horloge) {
        return new ca.vinaitsolution.vinasign.signature.application.HorodaterEmpreinte(horodatage,
                new ca.vinaitsolution.vinasign.signature.application.HorodaterEmpreinte.Comptage(mesure, noms), acces,
                new ca.vinaitsolution.vinasign.signature.application.HorodaterEmpreinte.Plans(plans, referentiel), horloge);
    }

    @Bean
    VerifierDocument verifierDocument(org.springframework.core.env.Environment env, AncresDeConfiance ancres, Clock horloge) {
        return new VerifierDocument(new VerificateurPades(ancres, horloge), env.getRequiredProperty("vinasign.enveloppes.taille-max", Long.class));
    }

    /** VS-191 : rapport PDF de la vérification publique, rédigé depuis les référentiels et mis en page par PDFBox. */
    @Bean
    ca.vinaitsolution.vinasign.signature.application.ProduireRapportVerification produireRapportVerification(VerifierDocument verification,
            ca.vinaitsolution.vinasign.commun.application.port.VersionListeDeConfiance liste, Clock horloge,
            ca.vinaitsolution.vinasign.referentiel.application.ConsulterReferentiel referentiels,
            ca.vinaitsolution.vinasign.commun.infrastructure.VinaSignProprietes proprietes,
            ca.vinaitsolution.vinasign.signature.application.port.RenduRapportVerification rendu) {
        return new ca.vinaitsolution.vinasign.signature.application.ProduireRapportVerification(
                new ca.vinaitsolution.vinasign.signature.application.ProduireRapportVerification.Sources(verification, liste, horloge),
                new ca.vinaitsolution.vinasign.signature.application.ProduireRapportVerification.Fabrication(referentiels,
                        new ca.vinaitsolution.vinasign.commun.domain.CodeLangue(proprietes.languePrincipale()), rendu));
    }

    static List<X509Certificate> certificats(String pem) {
        if (pem == null || pem.isBlank()) {
            return List.of();
        }
        try {
            return CertificateFactory.getInstance("X.509").generateCertificates(new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)))
                    .stream().map(X509Certificate.class::cast).toList();
        } catch (CertificateException e) {
            throw new IllegalStateException("Chaîne de certificats du cachet illisible.", e);
        }
    }
}
