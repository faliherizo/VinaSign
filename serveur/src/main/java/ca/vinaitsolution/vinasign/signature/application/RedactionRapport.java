package ca.vinaitsolution.vinasign.signature.application;

import ca.vinaitsolution.vinasign.commun.domain.CodeLangue;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Bloc;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Intertitre;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Ligne;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Paragraphe;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Tableau;
import ca.vinaitsolution.vinasign.signature.application.dto.RapportVerification;
import ca.vinaitsolution.vinasign.signature.application.dto.RapportVerification.SignatureVerifiee;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Rédaction du rapport de vérification (VS-191) : le verdict en langage clair d'abord, avec l'action à faire, puis le
 * document vérifié, le détail des contrôles et ce que le rapport n'atteste pas. Chaque texte vient d'un référentiel ; un
 * code absent du référentiel s'affiche tel quel plutôt que de faire échouer le rapport.
 */
final class RedactionRapport {

    /** Libellés dans la langue du rapport, par référentiel. */
    record Libelles(Map<String, String> textes, Map<String, String> indications, Map<String, String> sousIndications) {
    }

    private static final String AUCUN = "aucun";

    private final CodeLangue langue;
    private final Libelles libelles;
    private final DateTimeFormatter dates;

    RedactionRapport(CodeLangue langue, Libelles libelles) {
        this.langue = langue;
        this.libelles = libelles;
        this.dates = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG).withLocale(Locale.forLanguageTag(langue.valeur()))
                .withZone(ZoneId.of("UTC"));
    }

    /** Verdict en langage clair, dans le même ordre de gravité que la page {@code /verifier}. */
    static String verdict(RapportVerification r) {
        if (r.signatures().isEmpty()) {
            return "sans-signature";
        }
        if (!r.integre()) {
            return "modifie";
        }
        return r.surListeDeConfiance() ? "valide" : "hors-liste";
    }

    DocumentRapport rediger(ProduireRapportVerification.Constat c) {
        List<Bloc> blocs = new ArrayList<>();
        resultat(c.rapport(), blocs);
        blocs.add(new Intertitre(2, texte("document")));
        blocs.add(document(c));
        controles(c.rapport().signatures(), blocs);
        blocs.add(new Intertitre(2, texte("limites-titre")));
        blocs.add(new Paragraphe(texte("limites"), false));
        blocs.add(new Paragraphe(texte("confidentialite"), false));
        return new DocumentRapport(langue.valeur(), texte("titre"), blocs);
    }

    /** L'action à faire et la mention de preuve autonome ne s'ajoutent que si le référentiel en porte une pour ce verdict. */
    private void resultat(RapportVerification r, List<Bloc> blocs) {
        String verdict = verdict(r);
        blocs.add(new Intertitre(2, texte("resultat")));
        blocs.add(new Paragraphe(texte("verdict-" + verdict), true));
        String action = libelles.textes().get("action-" + verdict);
        if (action != null) {
            blocs.add(new Paragraphe(action, false));
        }
        if ("valide".equals(verdict) && r.signatures().stream().anyMatch(SignatureVerifiee::horodatageDeDocument)) {
            blocs.add(new Paragraphe(texte("autonome"), false));
        }
    }

    private Tableau document(ProduireRapportVerification.Constat c) {
        RapportVerification r = c.rapport();
        return new Tableau(List.of(
                new Ligne(texte("empreinte"), c.empreinte()),
                new Ligne(texte("verifie-le"), date(c.verifieLe())),
                new Ligne(texte("version-liste"), Long.toString(c.versionListe())),
                new Ligne(texte("format"), r.niveau().isBlank() ? texte(AUCUN) : r.niveau()),
                new Ligne(texte("integrite"), ouiNon(r.integre())),
                new Ligne(texte("liste-confiance"), ouiNon(r.surListeDeConfiance()))));
    }

    private void controles(List<SignatureVerifiee> signatures, List<Bloc> blocs) {
        blocs.add(new Intertitre(2, texte("controles")));
        if (signatures.isEmpty()) {
            blocs.add(new Paragraphe(texte("aucun-controle"), false));
        }
        for (int i = 0; i < signatures.size(); i++) {
            SignatureVerifiee s = signatures.get(i);
            blocs.add(new Intertitre(3, texte(s.horodatageDeDocument() ? "horodatage-document" : "signature") + " " + (i + 1)));
            blocs.add(signature(s));
        }
    }

    private Tableau signature(SignatureVerifiee s) {
        return new Tableau(List.of(
                new Ligne(texte("signataire"), s.signataire().isBlank() ? texte(AUCUN) : s.signataire()),
                new Ligne(texte("signature-valide"), ouiNon(s.valide())),
                new Ligne(texte("ancre"), ouiNon(s.ancreDeConfiance())),
                new Ligne(texte("horodatage"), s.horodatage() == null ? texte(AUCUN) : date(s.horodatage())),
                new Ligne(texte("indication"), libelles.indications().getOrDefault(s.indication(), s.indication())),
                new Ligne(texte("sous-indication"), s.sousIndication() == null ? texte(AUCUN)
                        : libelles.sousIndications().getOrDefault(s.sousIndication(), s.sousIndication()))));
    }

    private String date(Instant instant) {
        return dates.format(instant);
    }

    private String ouiNon(boolean vrai) {
        return texte(vrai ? "oui" : "non");
    }

    private String texte(String code) {
        return libelles.textes().getOrDefault(code, code);
    }
}
