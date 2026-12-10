package ca.vinaitsolution.vinasign.signature.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.ScellementOrganisations;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.CachetsDesOrganisations;
import org.springframework.stereotype.Component;

/** Le document final est scellé par le cachet que la signature retient pour l'organisation (VS-157, VS-171). */
@Component
class ScellementParOrganisation implements ScellementOrganisations {

    private final CachetsDesOrganisations cachets;

    ScellementParOrganisation(CachetsDesOrganisations cachets) {
        this.cachets = cachets;
    }

    @Override
    public byte[] scellerPdf(IdentifiantOrganisation organisation, byte[] pdf, String motif) {
        return scellerPdf(organisation, null, pdf, motif);
    }

    @Override
    public byte[] scellerPdf(IdentifiantOrganisation organisation, String juridiction, byte[] pdf, String motif) {
        return cachets.de(organisation, juridiction).scellerPdf(pdf, motif);
    }
}
