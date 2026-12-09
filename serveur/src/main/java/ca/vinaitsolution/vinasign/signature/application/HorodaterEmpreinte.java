package ca.vinaitsolution.vinasign.signature.application;

import ca.vinaitsolution.vinasign.commun.application.port.OrganisationCourante;
import ca.vinaitsolution.vinasign.commun.application.port.PlanOrganisations;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.signature.application.port.Horodatage;
import ca.vinaitsolution.vinasign.signature.application.port.MesureHorodatages;
import ca.vinaitsolution.vinasign.signature.domain.QuotaHorodatageAtteint;
import java.time.Clock;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Horodatage des documents d'une application cliente (VS-165) : l'application transmet le SHA-256 de son document,
 * VinaSign Time rend un jeton RFC 3161. Le quota mensuel vient du plan de l'organisation (attribut
 * {@code horodatagesParMois} du référentiel {@code plan} ; absent : sans limite) ; chaque jeton remis est compté pour la
 * facturation. Rien du document n'est reçu ni conservé.
 */
public class HorodaterEmpreinte {

    /** Usage du mois et quota du plan, s'il y en a un. */
    public record Usage(YearMonth mois, long horodatages, OptionalLong quota) {
    }

    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    static final CodeReferentiel PLANS = new CodeReferentiel("plan");
    static final String QUOTA = "horodatagesParMois";

    private final Horodatage horodatage;
    private final MesureHorodatages mesure;
    private final OrganisationCourante organisation;
    private final PlanOrganisations plans;
    private final ExigerValeurReferentiel referentiel;
    private final Clock horloge;

    /** Collaborateurs du plan et du quota. */
    public record Plans(PlanOrganisations plans, ExigerValeurReferentiel referentiel) {
    }

    public HorodaterEmpreinte(Horodatage horodatage, MesureHorodatages mesure, OrganisationCourante organisation, Plans plans, Clock horloge) {
        this.horodatage = horodatage;
        this.mesure = mesure;
        this.organisation = organisation;
        this.plans = plans.plans();
        this.referentiel = plans.referentiel();
        this.horloge = horloge;
    }

    public Horodatage.Jeton executer(String sha256Hex) {
        if (sha256Hex == null || !SHA256.matcher(sha256Hex).matches()) {
            throw new IllegalArgumentException("Empreinte SHA-256 attendue : 64 caractères hexadécimaux.");
        }
        IdentifiantOrganisation org = courante();
        YearMonth mois = YearMonth.now(horloge);
        if (!mesure.reserver(org, mois, quota(org))) {
            throw new QuotaHorodatageAtteint();
        }
        try {
            return horodatage.horodater(HexFormat.of().parseHex(sha256Hex));
        } catch (RuntimeException e) {
            mesure.liberer(org, mois);
            throw e;
        }
    }

    /** {@code mois} absent : le mois courant. */
    public Usage usage(YearMonth mois) {
        IdentifiantOrganisation org = courante();
        YearMonth periode = mois == null ? YearMonth.now(horloge) : mois;
        return new Usage(periode, mesure.compte(org, periode), quota(org));
    }

    private IdentifiantOrganisation courante() {
        return organisation.courante().orElseThrow(() -> new IllegalArgumentException("Organisation requise."));
    }

    private OptionalLong quota(IdentifiantOrganisation org) {
        return plans.plan(org).map(p -> referentiel.executer(PLANS, new CodeReferentiel(p)).attributs().get(QUOTA))
                .map(q -> OptionalLong.of(Long.parseLong(q))).orElse(OptionalLong.empty());
    }
}
