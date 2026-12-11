package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.AutoriteEnregistrementDEssai;
import ca.vinaitsolution.vinasign.confiance.application.SuivreCachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.SujetCachet;
import ca.vinaitsolution.vinasign.signature.application.port.CachetsDesOrganisations;
import ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Quand;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Cachets d'organisation (VS-171) : les services de confiance sont représentés par leur connecteur interne d'essai, en
 * mTLS ; les clés sont générées dans SoftHSM2. La tâche planifiée est espacée d'un jour : chaque passage est déclenché
 * par le scénario.
 */
public class EtapesCachetOrganisation {

    /** Connecteur interne d'essai et module SoftHSM2 (l'activation est dans {@link ContexteBdd}). */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Autorite {

        static final AutoriteEnregistrementDEssai CONNECTEUR;
        static final Path MODULE;

        static {
            try {
                CONNECTEUR = new AutoriteEnregistrementDEssai(Files.createTempDirectory("bdd-vs171-"));
                MODULE = JetonSoftHsm.module("bdd-cachets", true, false);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Bean
        DynamicPropertyRegistrar bddCachetsOrganisation() {
            String paquet = "spring.ssl.bundle.jks.confiance-bdd.";
            return r -> {
                r.add("vinasign.confiance.cachets.url", CONNECTEUR::url);
                r.add("vinasign.confiance.cachets.paquet-ssl", () -> "confiance-bdd");
                r.add(paquet + "keystore.location", () -> "file:" + CONNECTEUR.magasinClient);
                r.add(paquet + "keystore.password", () -> AutoriteEnregistrementDEssai.MOT_DE_PASSE);
                r.add(paquet + "keystore.type", () -> "PKCS12");
                r.add(paquet + "key.password", () -> AutoriteEnregistrementDEssai.MOT_DE_PASSE);
                r.add(paquet + "truststore.location", () -> "file:" + CONNECTEUR.magasinConfiance);
                r.add(paquet + "truststore.password", () -> AutoriteEnregistrementDEssai.MOT_DE_PASSE);
                r.add(paquet + "truststore.type", () -> "PKCS12");
                r.add("vinasign.confiance.cachets.module-pkcs11", MODULE::toString);
                r.add("vinasign.confiance.cachets.pin", () -> JetonSoftHsm.PIN);
            };
        }
    }

    @Autowired
    SuivreCachetsOrganisation suivi;

    @Autowired
    MeterRegistry metriques;

    @Autowired
    CachetsDesOrganisations cachets;

    @Autowired
    Api api;

    @Autowired
    ca.vinaitsolution.vinasign.commun.application.port.ScellementOrganisations scellement;

    private static final String DEMANDES = "/api/v1/platform/seal-requests";
    /** Opérateur d'enregistrement distinct du validateur ; le rôle n'est accordé qu'après MFA (référentiel). */
    private static final JwtRequestPostProcessor OPERATEUR = operateur("operateur-enregistrement-" + UUID.randomUUID());

    private static JwtRequestPostProcessor operateur(String sujet) {
        return jwt().jwt(j -> j.subject(sujet)).authorities(new SimpleGrantedAuthority("ROLE_operateur-enregistrement"));
    }

    @Autowired
    EtapesSession session;

    @Autowired
    EtapesOrganisation organisation;

    @Autowired
    EtapesOrganisationInscription inscription;

    private final Map<String, Double> alertesAvant = new java.util.HashMap<>();

    private UUID organisationDe(String nom) {
        return UUID.fromString(inscription.demande(nom));
    }

    private String sujet(String nom) {
        return SujetCachet.de(inscription.organisationDe(nom), new IdentifiantOrganisation(organisationDe(nom)));
    }

    private Map<String, Object> dernierCachet(String nom) {
        return session.base().queryForMap("SELECT * FROM cachet_organisation WHERE organisation = ? ORDER BY cree_le DESC LIMIT 1", organisationDe(nom));
    }

    private UUID enAttente(String nom) {
        return Autorite.CONNECTEUR.pour(sujet(nom)).stream()
                .filter(d -> "en-attente".equals(Autorite.CONNECTEUR.demandes.get(d).vue().get("etat"))).findFirst().orElseThrow();
    }

    private double alertes(String nature) {
        return metriques.counter("vinasign.cachets.alertes", "nature", nature).count();
    }

    @Alors("le cachet de l'organisation de {string} est demandé au nom de l'administrateur qui l'a validée")
    public void demande(String nom) {
        Map<String, Object> cachet = dernierCachet(nom);
        assertThat(cachet.get("etat")).isEqualTo("a-deposer");
        assertThat(cachet.get("demandeur")).isEqualTo(organisation.administrateurPlateforme());
        assertThat(cachet.get("sujet")).isEqualTo(sujet(nom));
        alertesAvant.put("refus", alertes("refus"));
        alertesAvant.put("echeance", alertes("echeance"));
    }

    @Quand("la tâche des cachets passe")
    public void passe() {
        suivi.executer();
    }

    @Alors("l'autorité d'enregistrement a reçu la demande du cachet de {string}, signée par sa clé, au nom de ce validateur")
    public void recue(String nom) throws Exception {
        var depot = Autorite.CONNECTEUR.demandes.get(enAttente(nom)).depot();
        assertThat(depot.get("demandeur").asString()).isEqualTo(organisation.administrateurPlateforme());
        assertThat(depot.get("profil").asString()).isEqualTo("cachet-organisation");
        assertThat(AutoriteEnregistrementDEssai.signee(depot)).as("preuve de possession").isTrue();
    }

    @Alors("le cachet de l'organisation de {string} est à l'étape {string}")
    public void etape(String nom, String etat) {
        assertThat(dernierCachet(nom).get("etat")).isEqualTo(etat);
    }

    @Quand("un opérateur d'enregistrement approuve le cachet de {string} pour {int} jours")
    public void approuve(String nom, int jours) throws Exception {
        Autorite.CONNECTEUR.approuver(enAttente(nom), Duration.ofDays(jours));
    }

    @Quand("un opérateur d'enregistrement refuse le cachet de {string} pour le motif {string}")
    public void refuse(String nom, String motif) {
        Autorite.CONNECTEUR.refuser(enAttente(nom), motif);
    }

    @Alors("le certificat délivré est installé auprès de la clé du cachet de {string}")
    public void installe(String nom) throws Exception {
        Map<String, Object> cachet = dernierCachet(nom);
        KeyStore jeton = KeyStore.getInstance("PKCS11", Security.getProvider("SunPKCS11").configure(Autorite.MODULE.toString()));
        jeton.load(null, JetonSoftHsm.PIN.toCharArray());
        X509Certificate installe = (X509Certificate) jeton.getCertificate("cachet-" + cachet.get("id"));
        assertThat(installe.getEncoded()).isEqualTo((byte[]) cachet.get("certificat"));
    }

    @Alors("une alerte « {word} » des cachets a été levée")
    public void alerte(String nature) {
        assertThat(alertes(nature)).isGreaterThan(alertesAvant.get(nature));
    }

    @Alors("un renouvellement du cachet de {string} est demandé au nom de la plateforme")
    public void renouvellement(String nom) {
        Map<String, Object> cachet = dernierCachet(nom);
        assertThat(cachet.get("etat")).isEqualTo("a-deposer");
        assertThat(cachet.get("demandeur")).isEqualTo(SuivreCachetsOrganisation.DEMANDEUR_RENOUVELLEMENT);
    }

    @Alors("le cachet précédent de {string} est remplacé")
    public void remplace(String nom) {
        assertThat(session.base().queryForList("SELECT etat FROM cachet_organisation WHERE organisation = ? ORDER BY cree_le", String.class,
                organisationDe(nom))).containsExactly("remplace", "emis");
    }

    @Alors("une empreinte signée pour l'organisation de {string} porte son propre cachet, vérifiable avec le document")
    public void signeeParSonCachet(String nom) throws Exception {
        byte[] document = ("Facture de " + nom).getBytes(StandardCharsets.UTF_8);
        byte[] cms = cachets.de(new IdentifiantOrganisation(organisationDe(nom))).signerEmpreinte(MessageDigest.getInstance("SHA-256").digest(document));
        CMSSignedData signee = new CMSSignedData(new CMSProcessableByteArray(document), cms);
        SignerInformation signataire = signee.getSignerInfos().getSigners().iterator().next();
        @SuppressWarnings("unchecked")
        X509CertificateHolder certificat = (X509CertificateHolder) signee.getCertificates().getMatches(signataire.getSID()).iterator().next();
        assertThat(certificat.getEncoded()).as("certificat du cachet émis à l'organisation").isEqualTo((byte[]) dernierCachet(nom).get("certificat"));
        assertThat(signataire.verify(new JcaSimpleSignerInfoVerifierBuilder().build(certificat))).isTrue();
    }

    @Alors("un opérateur d'enregistrement voit la demande de cachet de {string} en attente")
    public void voitEnAttente(String nom) throws Exception {
        api.executer(get(DEMANDES).with(OPERATEUR));
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(api.corps().findValuesAsString("sujet")).contains(sujet(nom));
        assertThat(api.corps().findValuesAsString("id")).contains(dernierCachet(nom).get("id").toString());
    }

    @Alors("le détail de la demande de cachet de {string} dit à son validateur qu'il ne peut pas décider : {string}")
    public void detailPourLeValidateur(String nom, String raison) throws Exception {
        api.executer(get(DEMANDES + "/" + dernierCachet(nom).get("id")).with(operateur(organisation.administrateurPlateforme())));
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(api.corps().get("demandeeParMoi").asBoolean()).isTrue();
        assertThat(api.corps().get("peutDecider").asBoolean()).isFalse();
        assertThat(api.corps().get("raison").asString()).isEqualTo(raison);
    }

    @Alors("le détail de la demande de cachet de {string} dit à un opérateur distinct qu'il peut décider, clé dans le module")
    public void detailPourUnOperateur(String nom) throws Exception {
        api.executer(get(DEMANDES + "/" + dernierCachet(nom).get("id")).with(OPERATEUR));
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        JsonNode d = api.corps();
        assertThat(d.get("sujet").asString()).isEqualTo(sujet(nom));
        assertThat(d.get("peutDecider").asBoolean()).isTrue();
        assertThat(d.get("demandeeParMoi").asBoolean()).isFalse();
        assertThat(d.path("raison").isMissingNode() || d.path("raison").isNull()).isTrue();
        assertThat(d.get("cleDansLeModule").asBoolean()).isTrue();
        assertThat(d.get("profil").asString()).isNotBlank();
        assertThat(d.get("autorite").asString()).isNotBlank();
        assertThat(d.get("organisationVerifieeLe").asString()).isNotBlank();
    }

    @Alors("le détail d'une demande de cachet inconnue est introuvable")
    public void detailInconnu() throws Exception {
        api.executer(get(DEMANDES + "/" + UUID.randomUUID()).with(OPERATEUR));
        assertThat(api.reponse().getStatus()).isEqualTo(404);
    }

    @Quand("l'administrateur qui a validé {string} approuve lui-même ce cachet comme opérateur")
    public void validateurApprouve(String nom) throws Exception {
        api.executer(post(DEMANDES + "/" + dernierCachet(nom).get("id") + "/approval").with(operateur(organisation.administrateurPlateforme())));
    }

    @Quand("un opérateur d'enregistrement approuve depuis le portail le cachet de {string}")
    public void approuveDepuisPortail(String nom) throws Exception {
        api.executer(post(DEMANDES + "/" + dernierCachet(nom).get("id") + "/approval").with(OPERATEUR));
    }

    @Quand("un opérateur d'enregistrement refuse depuis le portail le cachet de {string} pour le motif {string}")
    public void refuseDepuisPortail(String nom, String motif) throws Exception {
        api.executer(post(DEMANDES + "/" + dernierCachet(nom).get("id") + "/refusal").with(OPERATEUR).contentType(MediaType.APPLICATION_JSON)
                .content(api.json().writeValueAsString(Map.of("motif", motif))));
    }

    @Quand("un opérateur d'enregistrement refuse depuis le portail le cachet de {string} pour le premier motif proposé")
    public void refusePremierMotif(String nom) throws Exception {
        api.executer(get(DEMANDES + "/refusal-reasons").with(OPERATEUR));
        assertThat(api.corps().get(0).path("libelles").path("fr").asString()).as("libellé dans chaque langue").isNotBlank();
        refuseDepuisPortail(nom, api.corps().get(0).get("code").asString());
    }

    @Alors("un PDF finalisé pour l'organisation de {string} est scellé par son propre cachet")
    public void pdfScelleParSonCachet(String nom) throws Exception {
        java.io.ByteArrayOutputStream pdf = new java.io.ByteArrayOutputStream();
        try (var document = new org.apache.pdfbox.pdmodel.PDDocument()) {
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            document.save(pdf);
        }
        byte[] scelle = scellement.scellerPdf(new IdentifiantOrganisation(organisationDe(nom)), pdf.toByteArray(), "VinaSign essai");
        try (var document = org.apache.pdfbox.pdmodel.PDDocument.load(scelle)) {
            var signature = document.getSignatureDictionaries().get(0);
            // /Contents est complété de zéros jusqu'à sa taille réservée : seul le premier objet ASN.1 est la signature.
            var enveloppe = org.bouncycastle.asn1.cms.ContentInfo.getInstance(
                    org.bouncycastle.asn1.ASN1Primitive.fromByteArray(premierObjet(signature.getContents(scelle))));
            CMSSignedData cms = new CMSSignedData(new CMSProcessableByteArray(signature.getSignedContent(scelle)), enveloppe);
            SignerInformation signataire = cms.getSignerInfos().getSigners().iterator().next();
            @SuppressWarnings("unchecked")
            X509CertificateHolder certificat = (X509CertificateHolder) cms.getCertificates().getMatches(signataire.getSID()).iterator().next();
            assertThat(certificat.getEncoded()).isEqualTo((byte[]) dernierCachet(nom).get("certificat"));
            assertThat(signataire.verify(new JcaSimpleSignerInfoVerifierBuilder().build(certificat))).as("le document scellé est intact").isTrue();
        }
    }

    private static byte[] premierObjet(byte[] contenu) throws java.io.IOException {
        try (var lecteur = new org.bouncycastle.asn1.ASN1InputStream(contenu)) {
            return lecteur.readObject().getEncoded();
        }
    }
}
