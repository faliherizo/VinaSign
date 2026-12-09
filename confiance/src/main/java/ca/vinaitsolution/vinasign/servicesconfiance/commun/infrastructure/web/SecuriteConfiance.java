package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import java.util.Set;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.firewall.HttpFirewall;
import org.springframework.security.web.firewall.StrictHttpFirewall;

/**
 * Deux chaînes de sécurité, choisies par le connecteur qui reçoit la requête :
 * <ul>
 *   <li>public : sans authentification ; {@link SeparationDesConnecteurs} n'y laisse passer que les routes publiques ;</li>
 *   <li>interne : certificat client X.509 exigé par TLS, puis son CN doit figurer parmi les clients autorisés.</li>
 * </ul>
 * Ni session, ni CSRF : aucun navigateur n'appelle ce service avec des cookies.
 */
@Configuration
public class SecuriteConfiance {

    static final String ROLE_PLATEFORME = "PLATEFORME";

    /**
     * Pare-feu strict, sauf la barre oblique codée (%2F, simple ou double) : OCSP par GET la porte (RFC 6960 annexe A). Elle n'atteint ce
     * pare-feu que par le connecteur public ({@link ConnecteurPublic}) ; Tomcat la refuse encore sur le connecteur mTLS.
     */
    @Bean
    HttpFirewall pareFeu() {
        StrictHttpFirewall pareFeu = new StrictHttpFirewall();
        pareFeu.setAllowUrlEncodedSlash(true);
        // Le base64 d'une demande contient parfois « // » : refusée au hasard de son numéro de série sans cette exception.
        pareFeu.setAllowUrlEncodedDoubleSlash(true);
        return pareFeu;
    }

    @Bean
    @Order(1)
    SecurityFilterChain chainePublique(HttpSecurity http, ConnecteurPublic connecteurPublic) throws Exception {
        return sansEtat(http.securityMatcher(connecteurPublic::recoit))
                .authorizeHttpRequests(regles -> regles.anyRequest().permitAll())
                .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain chaineInterne(HttpSecurity http, ConfigurationExposition configuration) throws Exception {
        return sansEtat(http)
                .x509(x509 -> x509.subjectPrincipalRegex("CN=(.*?)(?:,|$)")
                        .userDetailsService(clientsAutorises(Set.copyOf(configuration.clientsAutorises()))))
                .authorizeHttpRequests(regles -> regles.anyRequest().hasRole(ROLE_PLATEFORME))
                .build();
    }

    static UserDetailsService clientsAutorises(Set<String> noms) {
        return nom -> {
            if (!noms.contains(nom)) {
                throw new UsernameNotFoundException("client non autorisé");
            }
            return User.withUsername(nom).password("").roles(ROLE_PLATEFORME).build();
        };
    }

    private static HttpSecurity sansEtat(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable());
    }
}
