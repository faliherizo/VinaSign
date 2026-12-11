package ca.vinaitsolution.vinasign.confiance.infrastructure.securite;

import ca.vinaitsolution.vinasign.confiance.application.port.ProfilActeurCourant;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Nom affiché d'après le jeton : {@code name}, sinon {@code preferred_username}, sinon {@code email} ; vide à défaut. */
public class ProfilActeurJeton implements ProfilActeurCourant {

    private static final List<String> REVENDICATIONS = List.of("name", "preferred_username", "email");

    @Override
    public String nomAffiche() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !(a.getPrincipal() instanceof Jwt jeton)) {
            return "";
        }
        return REVENDICATIONS.stream().map(jeton::getClaimAsString).filter(v -> v != null && !v.isBlank()).findFirst().orElse("");
    }
}
