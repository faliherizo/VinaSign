package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * AC que ce site exploite ou publie (VS-153, VS-175) : les AC en ligne, dont la clé est dans le module du site, et les
 * AC publiées seulement (la racine hors ligne). Jamais une clé ni un PIN : l'emplacement est un libellé de configuration.
 */
public interface InventaireAutorites {

    List<Autorite> autorites();

    /**
     * @param emplacementCle libellé décrivant où est la clé (ex. « HSM site A, partition 2 », « Hors ligne (coffre) »)
     * @param fin            fin de validité du certificat de l'AC
     * @param enLigne        vrai si la clé est ouverte par ce service ; faux pour une AC publiée seulement
     */
    record Autorite(String code, String sujet, String emplacementCle, Instant fin, boolean enLigne) {
        public Autorite {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(sujet, "sujet");
            Objects.requireNonNull(emplacementCle, "emplacement de la clé");
            Objects.requireNonNull(fin, "fin de validité");
        }
    }
}
