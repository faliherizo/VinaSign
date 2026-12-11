package ca.vinaitsolution.vinasign.signature.application;

import ca.vinaitsolution.vinasign.commun.application.port.VersionListeDeConfiance;
import ca.vinaitsolution.vinasign.commun.domain.CodeLangue;
import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import ca.vinaitsolution.vinasign.referentiel.application.ConsulterReferentiel;
import ca.vinaitsolution.vinasign.referentiel.application.dto.VueValeur;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.signature.application.dto.RapportVerification;
import ca.vinaitsolution.vinasign.signature.application.port.RenduRapportVerification;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Rapport PDF de VinaSign Verify (VS-191) : le document soumis est vérifié par {@link VerifierDocument}, exactement comme
 * par {@code POST /api/v1/verifications} (aucune seconde logique de validation), puis le résultat est rédigé dans la
 * langue demandée et mis en page. Le document n'est gardé que le temps de l'appel : seule son empreinte figure au rapport.
 */
public class ProduireRapportVerification {

    static final String TEXTES = "texte-rapport-verification";
    static final String INDICATIONS = "indication-validation";
    static final String SOUS_INDICATIONS = "sous-indication-validation";
    static final String LANGUES = "langue";

    /** Ce qui établit les faits du rapport : la vérification, l'état de la liste de confiance et l'heure. */
    public record Sources(VerifierDocument verification, VersionListeDeConfiance liste, Clock horloge) {
    }

    /** Libellés, langue de repli quand la langue demandée n'est pas offerte, et mise en page. */
    public record Fabrication(ConsulterReferentiel referentiels, CodeLangue repli, RenduRapportVerification rendu) {
    }

    /** Faits établis, avant rédaction. */
    record Constat(RapportVerification rapport, String empreinte, Instant verifieLe, long versionListe) {
    }

    private final Sources sources;
    private final Fabrication fabrication;

    public ProduireRapportVerification(Sources sources, Fabrication fabrication) {
        this.sources = sources;
        this.fabrication = fabrication;
    }

    /** Taille maximale acceptée, celle de la vérification : l'appelant n'a pas à lire au-delà. */
    public long tailleMax() {
        return sources.verification().tailleMax();
    }

    /**
     * @throws IllegalArgumentException si le contenu n'est pas un PDF dans la limite de taille (les mêmes refus que la
     *                                  vérification)
     */
    public byte[] executer(byte[] pdf, CodeLangue demandee) {
        long version = sources.liste().version();
        RapportVerification rapport = sources.verification().pdf(pdf);
        Constat constat = new Constat(rapport, Condensats.sha256Hex(pdf), sources.horloge().instant(), version);
        CodeLangue langue = offerte(demandee);
        RedactionRapport redaction = new RedactionRapport(langue,
                new RedactionRapport.Libelles(libelles(TEXTES, langue), libelles(INDICATIONS, langue), libelles(SOUS_INDICATIONS, langue)));
        return fabrication.rendu().rendre(redaction.rediger(constat));
    }

    /** La langue déclarée au PDF doit être celle de ses textes : une langue non offerte cède la place à la langue de repli. */
    private CodeLangue offerte(CodeLangue demandee) {
        return libelles(LANGUES, demandee).containsKey(demandee.valeur()) ? demandee : fabrication.repli();
    }

    private Map<String, String> libelles(String referentiel, CodeLangue langue) {
        return fabrication.referentiels().executer(new CodeReferentiel(referentiel), langue).valeurs().stream()
                .collect(Collectors.toMap(VueValeur::code, VueValeur::libelle));
    }
}
