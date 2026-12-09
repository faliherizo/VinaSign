package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure;

import java.math.BigInteger;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EtatCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port.SourceDesStatuts;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

/** Statut lu au registre du contexte « autorité », par son point d'entrée en lecture (aucun accès à sa table). */
public final class StatutsParRegistre implements SourceDesStatuts {

    private final ConsulterCertificat registre;

    public StatutsParRegistre(ConsulterCertificat registre) {
        this.registre = registre;
    }

    @Override
    public Statut statut(String autorite, BigInteger numero) {
        return registre.etat(autorite, numero).map(StatutsParRegistre::statut).orElseGet(Statut.Inconnu::new);
    }

    private static Statut statut(EtatCertificat etat) {
        return etat.revocation().<Statut>map(r -> new Statut.Revoque(r.le(), r.codeCrl())).orElseGet(Statut.Bon::new);
    }
}
