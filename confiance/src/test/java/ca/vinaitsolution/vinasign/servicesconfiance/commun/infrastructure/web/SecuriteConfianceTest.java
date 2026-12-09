package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class SecuriteConfianceTest {

    private final UserDetailsService clients = SecuriteConfiance.clientsAutorises(Set.of("plateforme"));

    @Test
    void un_client_de_la_liste_recoit_le_seul_role_plateforme() {
        var client = clients.loadUserByUsername("plateforme");
        assertThat(client.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_PLATEFORME");
    }

    @Test
    void un_nom_absent_ou_voisin_est_refuse() {
        assertThatThrownBy(() -> clients.loadUserByUsername("plateforme2")).isInstanceOf(UsernameNotFoundException.class);
        assertThatThrownBy(() -> clients.loadUserByUsername("PLATEFORME")).isInstanceOf(UsernameNotFoundException.class);
    }
}
