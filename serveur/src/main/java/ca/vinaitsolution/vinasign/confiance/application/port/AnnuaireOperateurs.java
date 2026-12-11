package ca.vinaitsolution.vinasign.confiance.application.port;

import java.util.Collection;
import java.util.Map;

/**
 * Nom affiché des membres du personnel de Vina sous leur identifiant opaque : les services de confiance ne connaissent
 * que l'identifiant, la console montre le nom. Tenu par la plateforme, au fil des connexions à la console.
 */
public interface AnnuaireOperateurs {

    void retenir(String identifiant, String nom);

    /** Noms connus parmi ces identifiants ; un identifiant inconnu est absent de la réponse. */
    Map<String, String> noms(Collection<String> identifiants);
}
