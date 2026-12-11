package ca.vinaitsolution.vinasign.signature.application;

import ca.vinaitsolution.vinasign.commun.application.port.ContexteAccesCourant;
import ca.vinaitsolution.vinasign.commun.application.port.NomsApplications;
import ca.vinaitsolution.vinasign.commun.application.port.PlanOrganisations;
import ca.vinaitsolution.vinasign.commun.domain.ContexteAcces;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.signature.application.port.Horodatage;
import ca.vinaitsolution.vinasign.signature.application.port.MesureHorodatages;
import ca.vinaitsolution.vinasign.signature.domain.QuotaHorodatageAtteint;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Horodatage des documents d'une application cliente (VS-165) : l'application transmet le SHA-256 de son document,
 * VinaSign Time rend un jeton RFC 3161. Le quota mensuel vient du plan de l'organisation (attribut
 * {@code horodatagesParMois} du référentiel {@code plan} ; absent : sans limite) ; chaque jeton remis est compté pour la
 * facturation, puis attribué à l'application cliente qui l'a demandé, pour que l'administrateur sache laquelle consomme
 * le quota. Rien du document n'est reçu ni conservé.
 */
public class HorodaterEmpreinte {

    /** Usage du mois, quota du plan s'il y en a un, et ventilation par application cliente. */
    public record Usage(YearMonth mois, long horodatages, OptionalLong quota, List<UsageApplication> applications) {

        public Usage {
            applications = List.copyOf(applications);
        }
    }

    /** Jetons remis à une application dans le mois ; son nom est absent si elle n'est plus au registre. */
    public record UsageApplication(String client, Optional<String> nom, long horodatages, Instant dernierAppel) {
    }

    /** Comptage facturé, et noms des applications qui l'expliquent. */
    public record Comptage(MesureHorodatages mesure, NomsApplications noms) {
    }

    /** Collaborateurs du plan et du quota. */
    public record Plans(PlanOrganisations plans, ExigerValeurReferentiel referentiel) {
    }

    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    static final CodeReferentiel PLANS = new CodeReferentiel("plan");
    static final String QUOTA = "horodatagesParMois";

    private final Horodatage horodatage;
    private final MesureHorodatages mesure;
    private final NomsApplications noms;
    private final ContexteAccesCourant acces;
    private final PlanOrganisations plans;
    private final ExigerValeurReferentiel referentiel;
    private final Clock horloge;

    public HorodaterEmpreinte(Horodatage horodatage, Comptage comptage, ContexteAccesCourant acces, Plans plans, Clock horloge) {
        this.horodatage = horodatage;
        this.mesure = comptage.mesure();
        this.noms = comptage.noms();
        this.acces = acces;
        this.plans = plans.plans();
        this.referentiel = plans.referentiel();
        this.horloge = horloge;
    }

    public Horodatage.Jeton executer(String sha256Hex) {
        if (sha256Hex == null || !SHA256.matcher(sha256Hex).matches()) {
            throw new IllegalArgumentException("Empreinte SHA-256 attendue : 64 caractères hexadécimaux.");
        }
        ContexteAcces contexte = acces.courant();
        IdentifiantOrganisation org = organisation(contexte);
        YearMonth mois = YearMonth.now(horloge);
        if (!mesure.reserver(org, mois, quota(org))) {
            throw new QuotaHorodatageAtteint();
        }
        Horodatage.Jeton jeton;
        try {
            jeton = horodatage.horodater(HexFormat.of().parseHex(sha256Hex));
        } catch (RuntimeException e) {
            mesure.liberer(org, mois);
            throw e;
        }
        attribuer(contexte, org, mois);
        return jeton;
    }

    /** Le portail n'est pas une application : un appel sans application compte, sans être ventilé. */
    private void attribuer(ContexteAcces contexte, IdentifiantOrganisation org, YearMonth mois) {
        if (contexte.client().isPresent() && !contexte.estPortail()) {
            mesure.attribuer(org, mois, contexte.client().get(), horloge.instant());
        }
    }

    /** {@code mois} absent : le mois courant. */
    public Usage usage(YearMonth mois) {
        IdentifiantOrganisation org = organisation(acces.courant());
        YearMonth periode = mois == null ? YearMonth.now(horloge) : mois;
        return new Usage(periode, mesure.compte(org, periode), quota(org), applications(org, periode));
    }

    private List<UsageApplication> applications(IdentifiantOrganisation org, YearMonth mois) {
        List<MesureHorodatages.ParApplication> ventilation = mesure.parApplication(org, mois);
        Map<String, String> nommees = ventilation.isEmpty() ? Map.of() : noms.deLOrganisationCourante();
        return ventilation.stream().map(a -> new UsageApplication(a.client(), Optional.ofNullable(nommees.get(a.client())),
                a.horodatages(), a.dernierAppel())).toList();
    }

    private static IdentifiantOrganisation organisation(ContexteAcces contexte) {
        return contexte.organisation().orElseThrow(() -> new IllegalArgumentException("Organisation requise."));
    }

    private OptionalLong quota(IdentifiantOrganisation org) {
        return plans.plan(org).map(p -> referentiel.executer(PLANS, new CodeReferentiel(p)).attributs().get(QUOTA))
                .map(q -> OptionalLong.of(Long.parseLong(q))).orElse(OptionalLong.empty());
    }
}
