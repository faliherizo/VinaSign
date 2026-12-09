package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Profil de certificat (RFC 5280, ETSI EN 319 412, EN 319 422 pour la TSA), lu de la configuration (VS-170). Le profil
 * refuse les combinaisons que la norme interdit ou que les vérificateurs rejettent :
 * <ul>
 *   <li>une AC signe certificats et CRL et ne porte pas d'usage étendu ; une entité finale ne signe ni l'un ni l'autre ;</li>
 *   <li>une TSA porte le seul usage étendu {@code timeStamping}, critique, et la seule signature numérique ;</li>
 *   <li>un délégué OCSP porte {@code OCSPSigning} pour être dispensé de vérification ({@code id-pkix-ocsp-nocheck}).</li>
 * </ul>
 *
 * @param code                  code du profil (racine, ac-emettrice, tsa…)
 * @param autorite              vrai pour une AC (basicConstraints cA)
 * @param longueurChemin        pathLenConstraint d'une AC ; absent : non contraint
 * @param usages                bits keyUsage
 * @param usagesEtendus         OID de l'extendedKeyUsage, dans l'ordre
 * @param usageEtenduCritique   criticité de l'extendedKeyUsage
 * @param politique             OID de politique de certification, sous l'arc d'entreprise de Vina
 * @param validite              durée de validité
 * @param ocspSansVerification  extension id-pkix-ocsp-nocheck (délégué OCSP)
 */
public record ProfilCertificat(String code, boolean autorite, OptionalInt longueurChemin, Set<UsageCle> usages,
                               List<String> usagesEtendus, boolean usageEtenduCritique, Optional<String> politique,
                               Duration validite, boolean ocspSansVerification) {

    public static final String HORODATAGE = "1.3.6.1.5.5.7.3.8";
    public static final String SIGNATURE_OCSP = "1.3.6.1.5.5.7.3.9";
    private static final Pattern OID = Pattern.compile("[0-2](\\.(0|[1-9][0-9]*))+");
    private static final Set<UsageCle> USAGES_AUTORITE = EnumSet.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL);

    public ProfilCertificat {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(longueurChemin, "longueur de chemin");
        Objects.requireNonNull(politique, "politique");
        Objects.requireNonNull(validite, "validité");
        usages = usages.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(usages));
        usagesEtendus = List.copyOf(usagesEtendus);
        if (usages.isEmpty()) {
            throw new ProfilIncoherent(code, "au moins un usage de clé");
        }
        if (validite.isNegative() || validite.isZero()) {
            throw new ProfilIncoherent(code, "validité strictement positive");
        }
        if (!usagesEtendus.stream().allMatch(o -> OID.matcher(o).matches()) || politique.filter(p -> !OID.matcher(p).matches()).isPresent()) {
            throw new ProfilIncoherent(code, "OID d'usage étendu ou de politique mal formé");
        }
        exigerCoherence(code, autorite, longueurChemin, usages, usagesEtendus, usageEtenduCritique, ocspSansVerification);
    }

    private static void exigerCoherence(String code, boolean autorite, OptionalInt longueurChemin, Set<UsageCle> usages,
                                        List<String> usagesEtendus, boolean critique, boolean ocspSansVerification) {
        if (autorite && (!usages.containsAll(USAGES_AUTORITE) || !usagesEtendus.isEmpty())) {
            throw new ProfilIncoherent(code, "une AC signe certificats et CRL, sans usage étendu");
        }
        if (!autorite && (usages.stream().anyMatch(USAGES_AUTORITE::contains) || longueurChemin.isPresent())) {
            throw new ProfilIncoherent(code, "une entité finale ne signe ni certificat ni CRL et n'a pas de longueur de chemin");
        }
        if (longueurChemin.isPresent() && longueurChemin.getAsInt() < 0) {
            throw new ProfilIncoherent(code, "longueur de chemin positive ou nulle");
        }
        if (usagesEtendus.contains(HORODATAGE)
                && (usagesEtendus.size() != 1 || !critique || !usages.equals(Set.of(UsageCle.SIGNATURE_NUMERIQUE)))) {
            throw new ProfilIncoherent(code, "une TSA porte le seul usage timeStamping, critique, et la seule signature numérique");
        }
        if (ocspSansVerification && !usagesEtendus.contains(SIGNATURE_OCSP)) {
            throw new ProfilIncoherent(code, "ocsp-nocheck n'a de sens que pour un délégué OCSP");
        }
    }

    public static final class ProfilIncoherent extends IllegalArgumentException {
        ProfilIncoherent(String code, String regle) {
            super("Profil « " + code + " » incohérent : " + regle + ".");
        }
    }
}
