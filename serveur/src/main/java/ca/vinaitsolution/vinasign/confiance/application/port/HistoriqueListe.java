package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import java.util.List;

/** Historique de la liste de confiance, en ajout seulement, dans l'ordre des versions. */
public interface HistoriqueListe {

    List<ModificationListe> toutes();

    /** @throws ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee.ListeModifieeEntreTemps si la version est déjà écrite */
    void consigner(ModificationListe modification);
}
