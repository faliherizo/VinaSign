package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import org.springframework.scheduling.annotation.Scheduled;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.PublierCrl;

/** Vérifie à intervalle régulier qu'une CRL est due ; chaque instance le fait, l'archive départage. */
public class PublicationCrlPlanifiee {

    private final PublierCrl publier;

    public PublicationCrlPlanifiee(PublierCrl publier) {
        this.publier = publier;
    }

    @Scheduled(initialDelayString = "${vinasign.confiance.crl.verification}",
            fixedDelayString = "${vinasign.confiance.crl.verification}")
    public void verifier() {
        publier.publierTout();
    }
}
