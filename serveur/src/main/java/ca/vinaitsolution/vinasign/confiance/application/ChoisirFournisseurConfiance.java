package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.commun.application.port.AdaptateursDeConfiance;
import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.commun.application.port.JournalAudit;
import ca.vinaitsolution.vinasign.commun.application.port.OrganisationCourante;
import ca.vinaitsolution.vinasign.commun.domain.EvenementAudit;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.ChoixFournisseurs;
import ca.vinaitsolution.vinasign.confiance.domain.CatalogueFournisseurs;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fournisseur de confiance de l'organisation courante, par juridiction (VS-157) : consulté pour chaque juridiction active
 * du référentiel, choisi parmi les fournisseurs actifs qui la couvrent et dont l'adaptateur est configuré. Chaque choix
 * est consigné au journal d'audit.
 */
public class ChoisirFournisseurConfiance {

    static final String ACTION = "fournisseur-confiance-choisi";

    /** Fournisseur effectif d'une juridiction ; {@code choisi} faux : c'est le fournisseur par défaut. */
    public record Vue(String juridiction, String fournisseur, boolean choisi) {
    }

    /** Référentiels lus et adaptateurs configurés. */
    public record Sources(Referentiels referentiels, ExigerValeurReferentiel exiger, AdaptateursDeConfiance adaptateurs) {
    }

    /** Organisation et acteur de la requête, journal d'audit, identifiants et horloge. */
    public record Contexte(OrganisationCourante organisation, ActeurCourant acteur, JournalAudit audit, GenerateurIdentifiant identifiants,
                           Clock horloge) {
    }

    private final ChoixFournisseurs choix;
    private final Sources sources;
    private final Contexte contexte;

    public ChoisirFournisseurConfiance(ChoixFournisseurs choix, Sources sources, Contexte contexte) {
        this.choix = choix;
        this.sources = sources;
        this.contexte = contexte;
    }

    public List<Vue> consulter() {
        IdentifiantOrganisation organisation = courante();
        CatalogueFournisseurs catalogue = CataloguesFournisseurs.lire(sources.referentiels());
        Map<String, String> choisis = choix.de(organisation);
        return CataloguesFournisseurs.juridictions(sources.referentiels()).stream().map(juridiction -> {
            String effectif = catalogue.effectif(juridiction, Optional.ofNullable(choisis.get(juridiction))).code();
            return new Vue(juridiction, effectif, effectif.equals(choisis.get(juridiction)));
        }).toList();
    }

    public Vue choisir(String juridiction, String fournisseur) {
        IdentifiantOrganisation organisation = courante();
        sources.exiger().executer(CataloguesFournisseurs.JURIDICTIONS, new CodeReferentiel(juridiction));
        CataloguesFournisseurs.lire(sources.referentiels()).choisissable(fournisseur, juridiction, sources.adaptateurs().disponibles());
        choix.enregistrer(organisation, juridiction, fournisseur, contexte.horloge().instant());
        contexte.audit().consigner(new EvenementAudit(contexte.identifiants().suivant(), organisation, contexte.acteur().courant(), ACTION,
                juridiction + ":" + fournisseur, contexte.horloge().instant()));
        return new Vue(juridiction, fournisseur, true);
    }

    private IdentifiantOrganisation courante() {
        return contexte.organisation().courante().orElseThrow(() -> new IllegalArgumentException("Organisation requise."));
    }
}
