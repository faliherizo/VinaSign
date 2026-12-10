package ca.vinaitsolution.vinasign.enveloppe.application;

import ca.vinaitsolution.vinasign.commun.application.port.SignaturePersonnelle;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteSignataire;
import ca.vinaitsolution.vinasign.enveloppe.application.port.CompositionDocument;
import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import ca.vinaitsolution.vinasign.enveloppe.application.port.VerrouEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.application.port.VersionsDocuments;
import ca.vinaitsolution.vinasign.enveloppe.domain.Enveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.IdentifiantEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.Signataire;
import ca.vinaitsolution.vinasign.enveloppe.domain.VersionDocument;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Révision du document au moment où le signataire agit (VS-130, VS-ADR-013). Une enveloppe « document » dont un
 * signataire a un niveau qui exige un certificat personnel (attribut {@code certificatPersonnel} du référentiel
 * {@code niveau-authentification}) se signe par révisions incrémentales :
 * <ul>
 *   <li>chaque signataire appose ses champs sur la dernière révision, sans en réécrire les octets ;</li>
 *   <li>celui dont le niveau l'exige y ajoute sa signature PAdES personnelle, avec sa vérification d'identité fraîche ;</li>
 *   <li>la finalisation n'ajoute ensuite que le cachet, l'horodatage et les données de validation.</li>
 * </ul>
 * Les autres enveloppes ne changent pas : leur document se compose à la finalisation.
 */
public class ReviserDocument {

    static final String REVISION = "revision";
    static final CodeReferentiel NIVEAUX = new CodeReferentiel("niveau-authentification");

    /** Document : versions, stockage, composition incrémentale, signature personnelle, verrou de l'enveloppe. */
    public record Outils(VersionsDocuments versions, StockageDocuments stockage, CompositionDocument composition, SignaturePersonnelle signature,
                         VerrouEnveloppes verrou) {
    }

    private final ServicesEnveloppe services;
    private final Outils outils;
    private final AppositionsEnveloppe appositions;
    private final ExigerValeurReferentiel referentiel;

    public ReviserDocument(ServicesEnveloppe services, Outils outils, AppositionsEnveloppe appositions, ExigerValeurReferentiel referentiel) {
        this.services = services;
        this.outils = outils;
        this.appositions = appositions;
        this.referentiel = referentiel;
    }

    /**
     * Dernière révision : la plus longue. Une révision incrémentale ne fait qu'ajouter des octets à la précédente ; la
     * taille ordonne donc la chaîne, même quand deux révisions portent le même instant.
     */
    public static Optional<VersionDocument> derniere(List<VersionDocument> versions) {
        return versions.stream().filter(v -> REVISION.equals(v.nature())).max(Comparator.comparingLong(VersionDocument::taille));
    }

    public boolean parRevisions(Enveloppe e) {
        return e.mode() == ModeEnveloppe.DOCUMENT && e.signataires().stream().anyMatch(s -> personnel(s.niveauExige()));
    }

    /** Après l'acte du signataire, dans sa transaction : tout échec annule l'acte. */
    public void apresSignature(Enveloppe e, IdentiteSignataire s) {
        if (!parRevisions(e)) {
            return;
        }
        outils.verrou().verrouiller(e.id());
        VersionDocument base = base(e.id());
        Signataire signataire = e.signataires().stream().filter(x -> x.id().equals(s.signataire())).findFirst().orElseThrow();
        byte[] pdf = outils.composition().reviser(base.verifier(outils.stockage().lire(base.cleObjet())),
                appositions.de(e, c -> c.signataire().equals(s.signataire())));
        boolean personnelle = personnel(signataire.niveauExige());
        if (personnelle) {
            pdf = outils.signature().signer(s, signataire.nom(), pdf);
        }
        VersionDocument revision = conserver(e, base, pdf);
        if (personnelle) {
            services.consigner(e, "signature-personnelle-apposee", Map.of("signataire", s.signataire().toString(), "sha256", revision.sha256()));
        }
    }

    /** Dernière révision, sinon la version la plus récente avant toute révision (originale ou préparée). */
    private VersionDocument base(IdentifiantEnveloppe id) {
        List<VersionDocument> versions = outils.versions().de(id);
        return derniere(versions).orElseGet(() -> versions.stream().max(Comparator.comparing(VersionDocument::creeLe))
                .orElseThrow(() -> new IllegalStateException("Enveloppe « document » sans version.")));
    }

    private VersionDocument conserver(Enveloppe e, VersionDocument base, byte[] pdf) {
        UUID id = services.identifiants().suivant();
        String cle = "enveloppes/" + e.organisation().valeur() + "/" + e.id().valeur() + "/revision-" + id + ".pdf";
        outils.stockage().ecrire(cle, pdf);
        VersionDocument revision = new VersionDocument(id, e.id(), REVISION, cle, HexFormat.of().formatHex(DeposerDocument.empreinte(pdf)), pdf.length,
                base.pages(), services.horloge().instant());
        outils.versions().ajouter(revision);
        return revision;
    }

    private boolean personnel(String niveau) {
        return niveau != null && "true".equals(referentiel.executer(NIVEAUX, new CodeReferentiel(niveau)).attributs().get("certificatPersonnel"));
    }
}
