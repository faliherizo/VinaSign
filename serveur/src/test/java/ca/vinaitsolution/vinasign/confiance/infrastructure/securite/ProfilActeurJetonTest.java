package ca.vinaitsolution.vinasign.confiance.infrastructure.securite;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Le nom affiché aux autres officiers vient du jeton, dans un ordre de préférence ; jamais d'identifiant à la place. */
class ProfilActeurJetonTest {

    private final ProfilActeurJeton profil = new ProfilActeurJeton();

    @AfterEach
    void oublier() {
        SecurityContextHolder.clearContext();
    }

    private static void connecter(Map<String, Object> revendications) {
        Jwt.Builder b = Jwt.withTokenValue("j").header("alg", "none").subject("officier-a");
        revendications.forEach(b::claim);
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(b.build()));
    }

    @Test
    void le_nom_prime_puis_l_identifiant_usuel_puis_le_courriel() {
        connecter(Map.of("name", "A. Tremblay", "preferred_username", "atremblay", "email", "a@exemple.test"));
        assertThat(profil.nomAffiche()).isEqualTo("A. Tremblay");
        connecter(Map.of("name", " ", "preferred_username", "atremblay", "email", "a@exemple.test"));
        assertThat(profil.nomAffiche()).isEqualTo("atremblay");
        connecter(Map.of("email", "a@exemple.test"));
        assertThat(profil.nomAffiche()).isEqualTo("a@exemple.test");
    }

    @Test
    void sans_revendication_sans_jeton_ou_sans_authentification_le_nom_est_vide() {
        connecter(Map.of());
        assertThat(profil.nomAffiche()).isEmpty();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("officier-a", null));
        assertThat(profil.nomAffiche()).isEmpty();
        SecurityContextHolder.clearContext();
        assertThat(profil.nomAffiche()).isEmpty();
    }
}
