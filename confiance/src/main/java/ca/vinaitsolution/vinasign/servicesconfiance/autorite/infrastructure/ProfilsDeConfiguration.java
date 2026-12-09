package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;

/** Traduit les profils de la configuration en profils du domaine : un champ absent ou vide vaut « non déclaré ». */
public final class ProfilsDeConfiguration {

    private ProfilsDeConfiguration() {
    }

    public static Map<String, ProfilCertificat> versDomaine(Map<String, ProfilConfigure> profils) {
        return profils.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> versDomaine(e.getKey(), e.getValue())));
    }

    public static ProfilCertificat versDomaine(String code, ProfilConfigure p) {
        return new ProfilCertificat(code, p.autorite(),
                p.longueurChemin() == null ? OptionalInt.empty() : OptionalInt.of(p.longueurChemin()), p.usages(),
                p.usagesEtendus() == null ? List.of() : p.usagesEtendus(), p.usageEtenduCritique(),
                Optional.ofNullable(p.politique()).filter(politique -> !politique.isBlank()), p.validite(),
                p.ocspSansVerification());
    }
}
