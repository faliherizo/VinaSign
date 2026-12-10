package ca.vinaitsolution.vinasign.commun.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.Operation;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;

/** VS-111 : le contrat publie les portées et rôles de chaque opération, lus de sa règle d'autorisation. */
class AutorisationDeclareeTest {

    @PreAuthorize("hasAuthority('SCOPE_classe')")
    static class Controleur {

        @PreAuthorize("(hasAuthority('SCOPE_enveloppes-creer') and hasAuthority('SCOPE_signataires-gerer')) or hasRole('preparateur')")
        public void methode() {
        }

        public void heritee() {
        }
    }

    static class SansRegle {

        public void libre() {
        }
    }

    @Test
    void portees_et_roles_sont_extraits_de_la_regle() {
        AutorisationDeclaree a = AutorisationDeclaree.de(
                "hasAnyAuthority('SCOPE_modeles-gerer', 'SCOPE_enveloppes-creer') or hasAnyRole('preparateur', 'auditeur') or hasRole('x')");
        assertThat(a.portees()).containsExactlyInAnyOrder("modeles-gerer", "enveloppes-creer");
        assertThat(a.roles()).containsExactlyInAnyOrder("preparateur", "auditeur", "x");
        assertThat(AutorisationDeclaree.de("isAuthenticated()").portees()).isEmpty();
        assertThat(AutorisationDeclaree.de(null).roles()).isEmpty();
        AutorisationDeclaree niee = AutorisationDeclaree.de("!hasRole('signataire') and !hasAuthority('SCOPE_x')");
        assertThat(niee.roles()).as("une clause niée ferme l'accès").isEmpty();
        assertThat(niee.portees()).isEmpty();
    }

    @Test
    void l_operation_porte_la_regle_de_sa_methode_sinon_celle_de_son_controleur() throws Exception {
        var personnalisation = new ContratApiConfiguration().autorisationsDeclarees();
        Operation methode = personnalisation.customize(new Operation(), new HandlerMethod(new Controleur(), Controleur.class.getMethod("methode")));
        assertThat(methode.getExtensions()).containsEntry("x-portees", List.of("enveloppes-creer", "signataires-gerer"))
                .containsEntry("x-roles", List.of("preparateur"));
        Operation heritee = personnalisation.customize(new Operation(), new HandlerMethod(new Controleur(), Controleur.class.getMethod("heritee")));
        assertThat(heritee.getExtensions()).containsEntry("x-portees", List.of("classe")).doesNotContainKey("x-roles");
        Operation libre = personnalisation.customize(new Operation(), new HandlerMethod(new SansRegle(), SansRegle.class.getMethod("libre")));
        assertThat(libre.getExtensions()).isNull();
    }
}
