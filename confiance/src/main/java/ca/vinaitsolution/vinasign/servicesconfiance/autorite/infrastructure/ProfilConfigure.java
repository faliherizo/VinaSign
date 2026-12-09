package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;

/**
 * Profil de certificat tel que la configuration le décrit ; le domaine en vérifie la cohérence ({@link ProfilCertificat}).
 * Données seules : la traduction vit dans {@link ProfilsDeConfiguration}, car PIT ne sait pas remplacer à chaud une
 * méthode d'un enregistrement (attribut Record).
 */
public record ProfilConfigure(boolean autorite, Integer longueurChemin, @NotEmpty Set<UsageCle> usages, List<String> usagesEtendus,
                              boolean usageEtenduCritique, String politique, @NotNull Duration validite,
                              boolean ocspSansVerification) {
}
