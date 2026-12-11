package ca.vinaitsolution.vinasign.signature.application;

import static ca.vinaitsolution.vinasign.support.Fabrique.type;
import static ca.vinaitsolution.vinasign.support.Fabrique.valeur;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.domain.CodeLangue;
import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import ca.vinaitsolution.vinasign.referentiel.application.ConsulterReferentiel;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Bloc;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Intertitre;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Ligne;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Paragraphe;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Tableau;
import ca.vinaitsolution.vinasign.signature.application.dto.RapportVerification;
import ca.vinaitsolution.vinasign.signature.application.dto.RapportVerification.SignatureVerifiee;
import ca.vinaitsolution.vinasign.signature.application.port.Verificateur;
import ca.vinaitsolution.vinasign.support.ReferentielsEnMemoire;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** VS-191 — rédaction du rapport à partir du résultat de la vérification, dans la langue demandée. */
class ProduireRapportVerificationTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-10T14:03:00Z");
    private static final Instant SIGNE_LE = Instant.parse("2026-11-02T09:30:00Z");
    private static final byte[] PDF = "%PDF-1.7 document".getBytes(StandardCharsets.US_ASCII);
    private static final SignatureVerifiee SIGNEE = new SignatureVerifiee("CN=Émilie", true, SIGNE_LE, false, true, "total-passed", null);
    private static final SignatureVerifiee HORODATAGE = new SignatureVerifiee("Horodatage de document", true, SIGNE_LE, true, true, "total-passed", null);

    private final AtomicReference<RapportVerification> resultat = new AtomicReference<>();
    private final AtomicReference<DocumentRapport> rendu = new AtomicReference<>();
    private final AtomicInteger verifications = new AtomicInteger();
    private final ReferentielsEnMemoire referentiels = new ReferentielsEnMemoire()
            .avec(type("langue", valeur("fr", 1, true), valeur("en", 2, true)))
            .avec(type(ProduireRapportVerification.TEXTES, textes()))
            .avec(type(ProduireRapportVerification.INDICATIONS, valeur("total-passed", 1, true), valeur("indeterminate", 2, true)))
            .avec(type(ProduireRapportVerification.SOUS_INDICATIONS, valeur("no-certificate-chain-found", 1, true)));

    private final Verificateur verificateur = new Verificateur() {
        @Override
        public RapportVerification pdf(byte[] pdf) {
            verifications.incrementAndGet();
            return resultat.get();
        }

        @Override
        public RapportVerification empreinte(byte[] sha256, byte[] cms) {
            throw new UnsupportedOperationException();
        }
    };

    private final ProduireRapportVerification produire = new ProduireRapportVerification(
            new ProduireRapportVerification.Sources(new VerifierDocument(verificateur, 1_000), () -> 7L, Clock.fixed(MAINTENANT, ZoneOffset.UTC)),
            new ProduireRapportVerification.Fabrication(new ConsulterReferentiel(referentiels, new CodeLangue("fr")), new CodeLangue("fr"),
                    d -> {
                        rendu.set(d);
                        return new byte[] {'%', 'P', 'D', 'F'};
                    }));

    /** Tous les textes du rapport sauf l'action des verdicts « valide » et « sans-signature », qui n'en ont pas. */
    private static ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel[] textes() {
        List<String> codes = List.of("titre", "resultat", "verdict-valide", "verdict-hors-liste", "action-hors-liste", "verdict-modifie",
                "action-modifie", "verdict-sans-signature", "autonome", "document", "empreinte", "verifie-le", "version-liste", "format",
                "integrite", "liste-confiance", "controles", "aucun-controle", "signature", "horodatage-document", "signataire",
                "signature-valide", "ancre", "horodatage", "indication", "sous-indication", "oui", "non", "aucun", "limites-titre", "limites",
                "confidentialite");
        return codes.stream().map(c -> valeur(c, codes.indexOf(c), true)).toArray(ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel[]::new);
    }

    private DocumentRapport produire(RapportVerification r, String langue) {
        resultat.set(r);
        assertThat(produire.executer(PDF, new CodeLangue(langue))).startsWith('%', 'P', 'D', 'F');
        return rendu.get();
    }

    private static List<String> paragraphes(DocumentRapport d) {
        return d.blocs().stream().filter(Paragraphe.class::isInstance).map(b -> ((Paragraphe) b).texte()).toList();
    }

    private static List<Ligne> lignes(DocumentRapport d) {
        List<Ligne> l = new ArrayList<>();
        d.blocs().stream().filter(Tableau.class::isInstance).forEach(b -> l.addAll(((Tableau) b).lignes()));
        return l;
    }

    private static String cellule(DocumentRapport d, String libelle) {
        return lignes(d).stream().filter(l -> l.libelle().equals(libelle)).findFirst().orElseThrow().valeur();
    }

    @Test
    void le_verdict_vient_d_abord_puis_le_document_les_controles_et_les_limites() {
        DocumentRapport d = produire(new RapportVerification(true, "PAdES-B-LTA", List.of(SIGNEE, HORODATAGE), true), "fr");
        assertThat(d.langue()).isEqualTo("fr");
        assertThat(d.titre()).isEqualTo("Libellé titre");
        Bloc premier = d.blocs().get(0);
        assertThat(premier).isEqualTo(new Intertitre(2, "Libellé resultat"));
        assertThat(d.blocs().get(1)).isEqualTo(new Paragraphe("Libellé verdict-valide", true));
        assertThat(d.blocs().get(2)).isEqualTo(new Paragraphe("Libellé autonome", false));
        assertThat(d.blocs()).containsSubsequence(new Intertitre(2, "Libellé document"), new Intertitre(2, "Libellé controles"),
                new Intertitre(3, "Libellé signature 1"), new Intertitre(3, "Libellé horodatage-document 2"), new Intertitre(2, "Libellé limites-titre"),
                new Paragraphe("Libellé limites", false), new Paragraphe("Libellé confidentialite", false));
        assertThat(verifications).hasValue(1);
    }

    @Test
    void le_document_est_designe_par_son_empreinte_la_date_de_verification_et_la_version_de_la_liste() {
        DocumentRapport d = produire(new RapportVerification(true, "PAdES-B-B", List.of(SIGNEE), true), "fr");
        assertThat(cellule(d, "Libellé empreinte")).isEqualTo(Condensats.sha256Hex(PDF));
        assertThat(cellule(d, "Libellé verifie-le")).contains("2026", "décembre", "14:03");
        assertThat(cellule(d, "Libellé version-liste")).isEqualTo("7");
        assertThat(cellule(d, "Libellé format")).isEqualTo("PAdES-B-B");
        assertThat(cellule(d, "Libellé integrite")).isEqualTo("Libellé oui");
        assertThat(cellule(d, "Libellé liste-confiance")).isEqualTo("Libellé oui");
    }

    @Test
    void chaque_controle_porte_les_libelles_des_referentiels_de_validation() {
        SignatureVerifiee horsListe = new SignatureVerifiee("", true, null, false, false, "indeterminate", "no-certificate-chain-found");
        DocumentRapport d = produire(new RapportVerification(true, "PAdES-B-B", List.of(horsListe), false), "en");
        assertThat(d.langue()).isEqualTo("en");
        assertThat(d.blocs().get(1)).isEqualTo(new Paragraphe("Label verdict-hors-liste", true));
        assertThat(d.blocs().get(2)).isEqualTo(new Paragraphe("Label action-hors-liste", false));
        assertThat(cellule(d, "Label signataire")).isEqualTo("Label aucun");
        assertThat(cellule(d, "Label signature-valide")).isEqualTo("Label oui");
        assertThat(cellule(d, "Label ancre")).isEqualTo("Label non");
        assertThat(cellule(d, "Label horodatage")).isEqualTo("Label aucun");
        assertThat(cellule(d, "Label indication")).isEqualTo("Label indeterminate");
        assertThat(cellule(d, "Label sous-indication")).isEqualTo("Label no-certificate-chain-found");
        assertThat(cellule(d, "Label liste-confiance")).isEqualTo("Label non");
    }

    @Test
    void une_signature_reussie_n_a_pas_de_motif_et_son_heure_attestee_est_datee_dans_la_langue() {
        DocumentRapport d = produire(new RapportVerification(true, "PAdES-B-T", List.of(SIGNEE), true), "en");
        assertThat(cellule(d, "Label signataire")).isEqualTo("CN=Émilie");
        assertThat(cellule(d, "Label sous-indication")).isEqualTo("Label aucun");
        assertThat(cellule(d, "Label horodatage")).contains("November", "2026");
        assertThat(paragraphes(d)).doesNotContain("Label autonome");
    }

    @Test
    void un_code_absent_du_referentiel_s_affiche_tel_quel() {
        SignatureVerifiee inconnue = new SignatureVerifiee("CN=X", false, null, false, false, "code-futur", "motif-futur");
        DocumentRapport d = produire(new RapportVerification(false, "PAdES-B-B", List.of(inconnue), false), "fr");
        assertThat(cellule(d, "Libellé indication")).isEqualTo("code-futur");
        assertThat(cellule(d, "Libellé sous-indication")).isEqualTo("motif-futur");
    }

    @Test
    void un_document_modifie_dit_l_action_a_faire() {
        DocumentRapport d = produire(new RapportVerification(false, "PAdES-B-B", List.of(SIGNEE), false), "fr");
        assertThat(paragraphes(d)).startsWith("Libellé verdict-modifie", "Libellé action-modifie");
        assertThat(cellule(d, "Libellé integrite")).isEqualTo("Libellé non");
    }

    @Test
    void un_document_sans_signature_n_a_ni_action_ni_controle_et_son_format_est_vide() {
        DocumentRapport d = produire(new RapportVerification(false, "", List.of(), false), "fr");
        assertThat(paragraphes(d)).containsExactly("Libellé verdict-sans-signature", "Libellé aucun-controle", "Libellé limites",
                "Libellé confidentialite");
        assertThat(cellule(d, "Libellé format")).isEqualTo("Libellé aucun");
    }

    @Test
    void une_langue_non_offerte_cede_la_place_a_la_langue_de_repli_declaree_au_pdf() {
        DocumentRapport d = produire(new RapportVerification(true, "PAdES-B-B", List.of(SIGNEE), true), "de");
        assertThat(d.langue()).isEqualTo("fr");
        assertThat(d.titre()).isEqualTo("Libellé titre");
    }

    @Test
    void les_refus_de_la_verification_s_appliquent_sans_rien_rendre() {
        assertThat(produire.tailleMax()).isEqualTo(1_000);
        assertThatThrownBy(() -> produire.executer("pas un pdf".getBytes(StandardCharsets.US_ASCII), new CodeLangue("fr")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> produire.executer(new byte[1_001], new CodeLangue("fr"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(rendu.get()).isNull();
        assertThat(verifications).hasValue(0);
    }

    @Test
    void le_verdict_suit_l_ordre_de_gravite_de_la_page_verifier() {
        assertThat(RedactionRapport.verdict(new RapportVerification(true, "", List.of(), true))).isEqualTo("sans-signature");
        assertThat(RedactionRapport.verdict(new RapportVerification(false, "x", List.of(SIGNEE), true))).isEqualTo("modifie");
        assertThat(RedactionRapport.verdict(new RapportVerification(true, "x", List.of(SIGNEE), false))).isEqualTo("hors-liste");
        assertThat(RedactionRapport.verdict(new RapportVerification(true, "x", List.of(SIGNEE), true))).isEqualTo("valide");
    }
}
