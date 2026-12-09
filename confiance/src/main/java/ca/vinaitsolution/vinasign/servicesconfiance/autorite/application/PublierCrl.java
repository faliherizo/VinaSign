package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.FabriqueCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.JournalDesCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.RegistreDesRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueCrl;

/**
 * Publie la CRL d'une AC quand sa période est échue (VS-181). Plusieurs instances peuvent tenter la même publication :
 * l'archive n'accepte qu'une CRL par numéro, la perdante s'efface sans erreur. La racine hors ligne publie la sienne en
 * cérémonie (VS-154) par ce même cas d'usage, avec une politique semestrielle.
 */
public class PublierCrl {

    static final int ESSAIS_URGENCE = 3;

    private final Map<String, PolitiqueCrl> politiques;
    private final ArchiveCrl archive;
    private final FabriqueCrl fabrique;
    private final Sources sources;

    public PublierCrl(Map<String, PolitiqueCrl> politiques, ArchiveCrl archive, FabriqueCrl fabrique, Sources sources) {
        this.politiques = Map.copyOf(politiques);
        this.archive = archive;
        this.fabrique = fabrique;
        this.sources = sources;
    }

    /** Registre des révocations, journal et horloge. */
    public record Sources(RegistreDesRevocations registre, JournalDesCrl journal, Clock horloge) {
        public Sources {
            Objects.requireNonNull(registre, "registre");
            Objects.requireNonNull(journal, "journal");
            Objects.requireNonNull(horloge, "horloge");
        }
    }

    /** @return la CRL publiée, ou rien si la période n'est pas échue ou si une autre instance l'a devancée */
    public Optional<CrlPubliee> publierSiNecessaire(String autorite) {
        PolitiqueCrl politique = politique(autorite);
        Instant maintenant = sources.horloge().instant();
        return politique.prochaine(archive.derniere(autorite), maintenant).flatMap(crl -> signer(autorite, crl, maintenant));
    }

    /**
     * Publie aussitôt une CRL qui porte une révocation qui vient d'être inscrite (VS-174). Si une autre instance publie
     * le même numéro au même moment, sa CRL peut avoir été signée avant l'inscription : la publication est reprise au
     * numéro suivant, jusqu'à {@value #ESSAIS_URGENCE} fois.
     *
     * @return la CRL publiée, ou rien si l'horloge est revenue avant la dernière CRL (publication suspendue)
     */
    public Optional<CrlPubliee> publierEnUrgence(String autorite) {
        PolitiqueCrl politique = politique(autorite);
        for (int essai = 0; essai < ESSAIS_URGENCE; essai++) {
            Instant maintenant = sources.horloge().instant();
            Optional<CrlPubliee> crl = politique.urgente(archive.derniere(autorite), maintenant);
            Optional<CrlPubliee> publiee = crl.flatMap(c -> signer(autorite, c, maintenant));
            if (crl.isEmpty() || publiee.isPresent()) {
                return publiee;
            }
        }
        throw new IllegalStateException("CRL d'urgence de l'AC « " + autorite + " » devancée " + ESSAIS_URGENCE + " fois.");
    }

    private PolitiqueCrl politique(String autorite) {
        PolitiqueCrl politique = politiques.get(autorite);
        if (politique == null) {
            throw new IllegalArgumentException("Aucune politique de CRL pour l'AC « " + autorite + " ».");
        }
        return politique;
    }

    private Optional<CrlPubliee> signer(String autorite, CrlPubliee crl, Instant maintenant) {
        byte[] der = fabrique.signerCrl(autorite, crl, sources.registre().revoques(autorite, maintenant));
        try {
            archive.enregistrer(autorite, crl, der);
        } catch (ArchiveCrl.NumeroCrlPris devancee) {
            return Optional.empty();
        }
        sources.journal().publiee(autorite, crl);
        return Optional.of(crl);
    }

    /** Toutes les AC dotées d'une politique, dans l'ordre de leur code. */
    public List<CrlPubliee> publierTout() {
        return politiques.keySet().stream().sorted().map(this::publierSiNecessaire).flatMap(Optional::stream).toList();
    }
}
