package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.AncresDeConfiance;
import ca.vinaitsolution.vinasign.commun.application.port.VersionListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.HistoriqueListe;
import ca.vinaitsolution.vinasign.confiance.domain.AncreDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.ListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import java.util.List;

/** Liste de confiance courante, rejouée depuis son historique, et cet historique lui-même. */
public class ConsulterListeDeConfiance implements AncresDeConfiance, VersionListeDeConfiance {

    private final HistoriqueListe historique;

    public ConsulterListeDeConfiance(HistoriqueListe historique) {
        this.historique = historique;
    }

    public ListeDeConfiance courante() {
        return ListeDeConfiance.rejouer(historique.toutes());
    }

    public List<ModificationListe> historique() {
        return historique.toutes();
    }

    @Override
    public List<byte[]> courantes() {
        return courante().ancres().stream().map(AncreDeConfiance::certificat).toList();
    }

    @Override
    public long version() {
        return courante().version();
    }
}
