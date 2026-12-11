package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.CertificatsDesAc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InventaireAutorites;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Inventaire tiré de la configuration : les certificats publiés (AC en ligne et racine), l'emplacement déclaré de chaque
 * clé. Les AC hors ligne d'abord (la racine en tête), puis par code.
 */
public final class InventaireConfigure implements InventaireAutorites {

    private final List<Autorite> autorites;

    /**
     * @param enLigne      AC en ligne de ce service, par code
     * @param publication  emplacements déclarés des AC publiées seulement
     */
    public InventaireConfigure(CertificatsDesAc certificats, Map<String, AcEnLigne> enLigne, PublicationProprietes publication) {
        this.autorites = certificats.publies().stream()
                .map(c -> {
                    AcEnLigne ac = enLigne.get(c.code());
                    String emplacement = ac == null ? publication.emplacement(c.code()) : ac.emplacementCle();
                    return new Autorite(c.code(), c.sujet(), emplacement, c.fin(), ac != null);
                })
                .sorted(Comparator.comparing(Autorite::enLigne).thenComparing(Autorite::code))
                .toList();
    }

    @Override
    public List<Autorite> autorites() {
        return autorites;
    }
}
