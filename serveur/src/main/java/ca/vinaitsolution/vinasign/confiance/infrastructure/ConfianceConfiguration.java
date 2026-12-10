package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.commun.application.port.AdaptateursDeConfiance;
import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.commun.application.port.JournalAudit;
import ca.vinaitsolution.vinasign.commun.application.port.OrganisationCourante;
import ca.vinaitsolution.vinasign.confiance.application.ChoisirFournisseurConfiance;
import ca.vinaitsolution.vinasign.confiance.application.ResoudreFournisseurConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.ChoixFournisseurs;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import org.springframework.beans.factory.annotation.Value;
import ca.vinaitsolution.vinasign.confiance.application.ConsulterListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.application.ModifierListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.HistoriqueListe;
import ca.vinaitsolution.vinasign.confiance.application.port.LecteurAncre;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfianceConfiguration {

    @Bean
    ConsulterListeDeConfiance consulterListeDeConfiance(HistoriqueListe historique) {
        return new ConsulterListeDeConfiance(historique);
    }

    @Bean
    ModifierListeDeConfiance modifierListeDeConfiance(HistoriqueListe historique, LecteurAncre lecteur,
                                                      ExigerValeurReferentiel referentiel, ActeurCourant acteur, Clock horloge) {
        return new ModifierListeDeConfiance(historique, lecteur, referentiel, new ModifierListeDeConfiance.Contexte(acteur, horloge));
    }

    /** Juridiction de la plateforme tant que les enveloppes ne portent pas la leur : un code du référentiel {@code juridiction}. */
    @Bean
    ResoudreFournisseurConfiance resoudreFournisseurConfiance(Referentiels referentiels, ChoixFournisseurs choix,
                                                              @Value("${vinasign.confiance.juridiction}") String juridiction) {
        return new ResoudreFournisseurConfiance(referentiels, choix, juridiction);
    }

    @Bean
    ChoisirFournisseurConfiance choisirFournisseurConfiance(ChoixFournisseurs choix, Referentiels referentiels, ExigerValeurReferentiel exiger,
                                                            AdaptateursDeConfiance adaptateurs, OrganisationCourante organisation,
                                                            ActeurCourant acteur, JournalAudit audit, GenerateurIdentifiant identifiants,
                                                            Clock horloge) {
        return new ChoisirFournisseurConfiance(choix, new ChoisirFournisseurConfiance.Sources(referentiels, exiger, adaptateurs),
                new ChoisirFournisseurConfiance.Contexte(organisation, acteur, audit, identifiants, horloge));
    }

    /**
     * Certificats individuels pour la signature personnelle (VS-130) : par l'AC Vina quand les services de confiance sont
     * activés ({@code vinasign.confiance.individuels.actif}), refusés sinon.
     */
    @org.springframework.context.annotation.Bean
    ca.vinaitsolution.vinasign.commun.application.port.CertificatsIndividuels certificatsIndividuels(
            org.springframework.beans.factory.ObjectProvider<ca.vinaitsolution.vinasign.confiance.application.SignerAvecCertificatIndividuel> signer) {
        var actif = signer.getIfAvailable();
        return actif == null ? new CertificatsIndividuelsAbsents() : new CertificatsIndividuelsParAc(actif);
    }
}
