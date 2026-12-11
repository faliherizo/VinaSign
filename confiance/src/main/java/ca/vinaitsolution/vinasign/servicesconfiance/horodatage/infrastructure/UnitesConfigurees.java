package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.InventaireUnites;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PeriodeUsageCle;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Unités d'horodatage lues de la configuration au démarrage : certificat de chaque unité (sujet, validité), période
 * d'usage de sa clé, emplacement déclaré. Par code d'unité.
 */
public final class UnitesConfigurees implements InventaireUnites {

    private final List<Unite> unites;

    public UnitesConfigurees(HorodatageProprietes proprietes) {
        this.unites = new TreeMap<>(proprietes.unites()).entrySet().stream()
                .map(u -> unite(u, proprietes))
                .toList();
    }

    private static Unite unite(Map.Entry<String, HorodatageProprietes.Unite> u, HorodatageProprietes p) {
        X509Certificate certificat = ChainePem.lire(u.getValue().chaine()).get(0);
        PeriodeUsageCle periode = PeriodeUsageCle.depuisValidite(u.getKey(), certificat.getNotBefore().toInstant(),
                certificat.getNotAfter().toInstant(), p.usageCle());
        return new Unite(periode, certificat.getSubjectX500Principal().getName(), u.getValue().emplacementCle());
    }

    @Override
    public List<Unite> unites() {
        return unites;
    }
}
