package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite.AutoriteSupervisee;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite.CrlPubliee;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite.Horodatage;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite.SourceTemps;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite.StatutCertificats;
import ca.vinaitsolution.vinasign.confiance.application.port.SupervisionConfiance;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Supervision de chaque site des services de confiance, sur son connecteur interne (mTLS). Un site qui ne répond pas, ou
 * mal, est rendu injoignable sans interrompre la lecture des autres : c'est précisément ce que la console doit montrer.
 */
public class SupervisionConfianceHttp implements SupervisionConfiance {

    private final Map<String, RestClient> sites;
    private final Clock horloge;

    /** @param sites client de chaque site, sous son code, dans l'ordre d'affichage */
    public SupervisionConfianceHttp(Map<String, RestClient> sites, Clock horloge) {
        this.sites = sites;
        this.horloge = horloge;
    }

    @Override
    public List<SupervisionSite> sites() {
        List<SupervisionSite> etats = new ArrayList<>();
        sites.forEach((code, client) -> etats.add(lire(code, client)));
        return List.copyOf(etats);
    }

    private SupervisionSite lire(String code, RestClient client) {
        try {
            Releve lu = client.get().uri("/interne/v1/supervision").accept(MediaType.APPLICATION_JSON).retrieve().body(Releve.class);
            return lu == null ? SupervisionSite.injoignable(code, horloge.instant()) : lu.sous(code);
        } catch (RestClientException muet) {
            return SupervisionSite.injoignable(code, horloge.instant());
        }
    }

    /**
     * Ce que le site rend de lui-même. Il ne dit pas s'il est joignable — c'est le relais qui le constate — et le code
     * retenu est celui que la plateforme lui connaît, pas son nom interne.
     */
    private record Releve(String site, Instant le, Horodatage horodatage, List<SourceTemps> sources, StatutCertificats statut,
                          List<CrlPubliee> crl, List<AutoriteSupervisee> autorites) {

        SupervisionSite sous(String code) {
            return new SupervisionSite(code, true, le, horodatage, sources, statut, crl, autorites);
        }
    }
}
