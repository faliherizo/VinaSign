package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.util.Map;
import java.util.Set;

/**
 * Profils ouverts à l'enregistrement, par AC émettrice. Seuls des profils d'entité finale y figurent : un certificat
 * d'AC, de TSA ou de délégué OCSP ne s'obtient qu'en cérémonie (VS-154) ou par l'exploitation, jamais sur demande.
 */
public record PolitiqueEnregistrement(Map<String, Set<String>> admissibles) {

    public PolitiqueEnregistrement {
        admissibles = Map.copyOf(admissibles);
    }

    public ObjetDemande exigerAdmissible(ObjetDemande objet) {
        if (!admissibles.getOrDefault(objet.autorite(), Set.of()).contains(objet.profil())) {
            throw new ObjetInadmissible(objet.autorite(), objet.profil());
        }
        return objet;
    }
}
