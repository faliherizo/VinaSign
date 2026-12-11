package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.CertificatsDesAc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.PolitiquesPubliees;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatAc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiquePubliee;

/** Ce que Vina publie pour qu'un vérificateur trouve ses ancres (VS-175) : certificats d'AC, empreintes, politiques. */
public class ConsulterPublications {

    private final CertificatsDesAc certificats;
    private final PolitiquesPubliees politiques;

    public ConsulterPublications(CertificatsDesAc certificats, PolitiquesPubliees politiques) {
        this.certificats = certificats;
        this.politiques = politiques;
    }

    /** Dans l'ordre de leur code. */
    public List<CertificatAc> certificatsAc() {
        return certificats.publies().stream().sorted(Comparator.comparing(CertificatAc::code)).toList();
    }

    public Optional<byte[]> certificat(String code) {
        return certificats.publies().stream().filter(c -> c.code().equals(code)).findFirst().map(CertificatAc::der);
    }

    public Optional<byte[]> politique(String code) {
        return politiques.document(code);
    }

    /** Documents de politique publiés, dans l'ordre de leur code. */
    public List<PolitiquePubliee> politiques() {
        return politiques.inventaire().stream().sorted(Comparator.comparing(PolitiquePubliee::code)).toList();
    }
}
