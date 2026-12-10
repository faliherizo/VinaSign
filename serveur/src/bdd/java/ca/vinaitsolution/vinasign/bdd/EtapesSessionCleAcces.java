package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import tools.jackson.databind.JsonNode;
import com.webauthn4j.data.AttestationConveyancePreference;
import com.webauthn4j.data.AuthenticatorAssertionResponse;
import com.webauthn4j.data.AuthenticatorAttestationResponse;
import com.webauthn4j.data.AuthenticatorSelectionCriteria;
import com.webauthn4j.data.PublicKeyCredential;
import com.webauthn4j.data.PublicKeyCredentialCreationOptions;
import com.webauthn4j.data.PublicKeyCredentialDescriptor;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialRequestOptions;
import com.webauthn4j.data.PublicKeyCredentialRpEntity;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.PublicKeyCredentialUserEntity;
import com.webauthn4j.data.ResidentKeyRequirement;
import com.webauthn4j.data.UserVerificationRequirement;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.test.EmulatorUtil;
import com.webauthn4j.test.authenticator.webauthn.WebAuthnAuthenticatorAdaptor;
import com.webauthn4j.test.client.ClientPlatform;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Clés d'accès des signataires récurrents (WebAuthn) : un authentificateur émulé crée et utilise la clé comme le ferait le
 * navigateur, pour la partie de confiance et l'origine configurées.
 */
public class EtapesSessionCleAcces {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder D64 = Base64.getUrlDecoder();

    @Autowired
    Api api;

    @Autowired
    EtapesSession session;

    @Value("${vinasign.session.cles-acces.origine}")
    String origine;

    private ClientPlatform navigateur;
    private byte[] cle;
    private Map<String, String> assertion;

    private ClientPlatform navigateur() {
        if (navigateur == null) {
            navigateur = new ClientPlatform(new Origin(origine), new WebAuthnAuthenticatorAdaptor(EmulatorUtil.PACKED_AUTHENTICATOR));
        }
        return navigateur;
    }

    private MockHttpServletResponse cles(String nom, String chemin, Object corps) throws Exception {
        return session.depuisSession(nom, post("/api/v1/signataire/cles-acces/" + chemin), corps);
    }

    @Quand("{string} demande à enregistrer une clé d'accès")
    public void optionsEnregistrement(String nom) throws Exception {
        cles(nom, "enregistrement/options", null);
    }

    @Quand("{string} enregistre une clé d'accès de son appareil")
    public void enregistre(String nom) throws Exception {
        MockHttpServletResponse r = cles(nom, "enregistrement/options", null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        JsonNode o = api.corps();
        PublicKeyCredential<AuthenticatorAttestationResponse, ?> cree = navigateur().create(new PublicKeyCredentialCreationOptions(
                new PublicKeyCredentialRpEntity(o.get("rpId").asString(), "VinaSign"),
                new PublicKeyCredentialUserEntity(D64.decode(o.get("identifiantUtilisateur").asString()), "signataire", o.get("nomAffiche").asString()),
                new DefaultChallenge(D64.decode(o.get("defi").asString())),
                List.of(new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.ES256)), o.get("delaiMs").asLong(),
                List.of(), new AuthenticatorSelectionCriteria(null, ResidentKeyRequirement.PREFERRED, UserVerificationRequirement.REQUIRED),
                AttestationConveyancePreference.NONE, null));
        cle = cree.getRawId();
        cles(nom, "enregistrement", Map.of("attestationObject", B64.encodeToString(cree.getResponse().getAttestationObject()),
                "clientDataJSON", B64.encodeToString(cree.getResponse().getClientDataJSON())));
    }

    @Quand("{string} présente une attestation falsifiée de clé d'accès")
    public void falsifiee(String nom) throws Exception {
        cles(nom, "enregistrement/options", null);
        cles(nom, "enregistrement", Map.of("attestationObject", B64.encodeToString("faux".getBytes()), "clientDataJSON", B64.encodeToString("{}".getBytes())));
    }

    @Quand("{string} s'authentifie avec sa clé d'accès")
    public void authentifie(String nom) throws Exception {
        MockHttpServletResponse r = cles(nom, "authentification/options", null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        JsonNode a = api.corps();
        List<PublicKeyCredentialDescriptor> permises = new ArrayList<>();
        a.get("clesPermises").forEach(c -> permises.add(new PublicKeyCredentialDescriptor(PublicKeyCredentialType.PUBLIC_KEY, D64.decode(c.asString()), null)));
        assertThat(permises).as("la clé enregistrée est proposée").anyMatch(d -> java.util.Arrays.equals(d.getId(), cle));
        PublicKeyCredential<AuthenticatorAssertionResponse, ?> signee = navigateur().get(new PublicKeyCredentialRequestOptions(
                new DefaultChallenge(D64.decode(a.get("defi").asString())), a.get("delaiMs").asLong(), a.get("rpId").asString(), permises,
                UserVerificationRequirement.REQUIRED, null));
        assertion = Map.of("credentialId", B64.encodeToString(signee.getRawId()),
                "authenticatorData", B64.encodeToString(signee.getResponse().getAuthenticatorData()),
                "clientDataJSON", B64.encodeToString(signee.getResponse().getClientDataJSON()),
                "signature", B64.encodeToString(signee.getResponse().getSignature()));
        cles(nom, "authentification", assertion);
    }

    @Quand("{string} rejoue la même réponse de clé d'accès")
    public void rejoue(String nom) throws Exception {
        cles(nom, "authentification", assertion);
    }

    @Quand("{string} demande à s'authentifier par clé d'accès")
    public void optionsAuthentification(String nom) throws Exception {
        cles(nom, "authentification/options", null);
    }

    @Quand("on demande à s'authentifier par clé d'accès sans session de signataire")
    public void sansSession() throws Exception {
        api.executer(post("/api/v1/signataire/cles-acces/authentification/options"));
    }

    @Etantdonné("{string} reçoit une nouvelle enveloppe de la même application, à la même adresse, au niveau d'authentification {string}")
    public void nouvelleEnveloppe(String nom, String niveau) throws Exception {
        String courriel = session.courriel(nom);
        Map<String, Object> s = session.signataire(nom, 1, courriel.toUpperCase(java.util.Locale.ROOT));
        s.put("niveau", session.code("niveau-authentification", niveau));
        session.envoyer(List.of(s));
    }

    @Alors("la session de {string} est authentifiée par clé matérielle")
    public void parCleMaterielle(String nom) throws Exception {
        assertThat(session.base().queryForObject("SELECT amr FROM session_signataire WHERE empreinte_jeton = ?", String.class,
                EtapesSession.sha256(session.jetonSession(nom)))).isEqualTo("hwk");
    }
}
