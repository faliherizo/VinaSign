package ca.vinaitsolution.vinasign.acces.infrastructure;

import ca.vinaitsolution.vinasign.acces.application.port.RegistreApplications;
import ca.vinaitsolution.vinasign.acces.domain.ApplicationCliente;
import ca.vinaitsolution.vinasign.commun.application.port.NomsApplications;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Noms des applications de l'organisation courante, lus dans le registre des applications clientes (sous la RLS). */
@Component
class NomsApplicationsRegistre implements NomsApplications {

    private final RegistreApplications registre;

    NomsApplicationsRegistre(RegistreApplications registre) {
        this.registre = registre;
    }

    @Override
    public Map<String, String> deLOrganisationCourante() {
        return registre.deLOrganisationCourante().stream()
                .collect(Collectors.toUnmodifiableMap(a -> a.client().valeur(), ApplicationCliente::nom));
    }
}
