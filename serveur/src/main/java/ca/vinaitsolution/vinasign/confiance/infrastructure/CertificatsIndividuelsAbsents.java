package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.CertificatsIndividuels;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import ca.vinaitsolution.vinasign.commun.domain.SignaturePersonnelleRefusee;
import java.util.function.Function;

/** Plateforme sans services de confiance : aucun certificat individuel ne peut être émis (VS-130). */
public class CertificatsIndividuelsAbsents implements CertificatsIndividuels {

    @Override
    public <T> T avec(String sujet, IdentiteVerifiee identite, Function<CleIndividuelle, T> usage) {
        throw SignaturePersonnelleRefusee.indisponible();
    }
}
