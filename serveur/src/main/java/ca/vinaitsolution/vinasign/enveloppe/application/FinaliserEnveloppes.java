package ca.vinaitsolution.vinasign.enveloppe.application;

import ca.vinaitsolution.vinasign.commun.application.port.ExecutionOrganisation;
import ca.vinaitsolution.vinasign.commun.application.port.ScellementOrganisations;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.enveloppe.application.port.CompositionDocument;
import ca.vinaitsolution.vinasign.enveloppe.application.port.EnveloppesAFinaliser;
import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import ca.vinaitsolution.vinasign.enveloppe.application.port.VersionsDocuments;
import ca.vinaitsolution.vinasign.enveloppe.domain.Enveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.IdentifiantEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.StatutEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.VersionDocument;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Finalisation (VS-070), tâche de plateforme : pour chaque enveloppe dont toutes les signatures sont recueillies, le
 * document préparé est relu et son empreinte revérifiée, les signatures et valeurs y sont apposées, le tout est scellé
 * par le cachet et conservé comme version finale immuable ; l'enveloppe n'est complétée qu'ensuite. Une reprise après
 * une interruption réutilise la version finale déjà conservée : jamais de second scellement. Une enveloppe signée par
 * révisions (VS-130) porte déjà les appositions et les signatures personnelles : sa dernière révision est scellée telle
 * quelle, par-dessus, sans être recomposée.
 */
public class FinaliserEnveloppes {

    static final String ACTEUR = "plateforme:finalisation";
    static final String FINAL = "final";

    /** Lectures et écritures du document. */
    public record Documents(VersionsDocuments versions, StockageDocuments stockage, AppositionsEnveloppe appositions,
                            CompositionDocument composition, ScellementOrganisations scellement) {
    }

    private final EnveloppesAFinaliser aFinaliser;
    private final ExecutionOrganisation execution;
    private final ServicesEnveloppe services;
    private final Documents documents;
    private final int lot;

    public FinaliserEnveloppes(EnveloppesAFinaliser aFinaliser, ExecutionOrganisation execution, ServicesEnveloppe services, Documents documents,
                               int lot) {
        this.aFinaliser = aFinaliser;
        this.execution = execution;
        this.services = services;
        this.documents = documents;
        this.lot = lot;
    }

    /** Rend le nombre d'enveloppes complétées ; chacune dans sa propre transaction, au nom de son organisation. */
    public int executer() {
        int n = 0;
        for (EnveloppesAFinaliser.AFinaliser a : aFinaliser.aFinaliser(lot)) {
            if (Boolean.TRUE.equals(execution.pour(new IdentifiantOrganisation(a.organisation()), ACTEUR,
                    () -> finaliser(new IdentifiantEnveloppe(a.enveloppe()))))) {
                n++;
            }
        }
        return n;
    }

    boolean finaliser(IdentifiantEnveloppe id) {
        Optional<Enveloppe> trouvee = services.enveloppes().parId(id).filter(e -> e.statut() == StatutEnveloppe.ENVOYEE && e.toutesSignees());
        if (trouvee.isEmpty()) {
            return false;
        }
        Enveloppe e = trouvee.get();
        Map<String, String> donnees = e.mode() == ModeEnveloppe.DOCUMENT ? Map.of("sha256", versionFinale(e).sha256()) : Map.of();
        Enveloppe completee = e.completer(services.horloge().instant());
        services.enveloppes().remplacer(completee);
        services.consigner(completee, "enveloppe-completee", donnees);
        return true;
    }

    /** Version finale déjà conservée (reprise), sinon composée, scellée et conservée maintenant. */
    private VersionDocument versionFinale(Enveloppe e) {
        List<VersionDocument> versions = documents.versions().de(e.id());
        Optional<VersionDocument> existante = versions.stream().filter(v -> FINAL.equals(v.nature())).findFirst();
        if (existante.isPresent()) {
            return existante.get();
        }
        Optional<VersionDocument> revision = ReviserDocument.derniere(versions);
        VersionDocument source = revision.or(() -> versions.stream().max(Comparator.comparing(VersionDocument::creeLe)))
                .orElseThrow(() -> new IllegalStateException("Enveloppe « document » sans version."));
        byte[] document = revision.isPresent() ? lireVerifie(source)
                : documents.composition().composer(lireVerifie(source), documents.appositions().de(e, c -> true));
        byte[] scelle = documents.scellement().scellerPdf(e.organisation(), e.juridiction(), document, "VinaSign " + e.id().valeur());
        // Clé propre à chaque tentative : un objet écrit par une tentative interrompue (stockage WORM) ne bloque pas la reprise.
        UUID version = services.identifiants().suivant();
        String cle = "enveloppes/" + e.organisation().valeur() + "/" + e.id().valeur() + "/final-" + version + ".pdf";
        documents.stockage().ecrire(cle, scelle);
        VersionDocument finale = new VersionDocument(version, e.id(), FINAL, cle, sha256(scelle), scelle.length, source.pages(),
                services.horloge().instant());
        documents.versions().ajouter(finale);
        return finale;
    }

    private byte[] lireVerifie(VersionDocument v) {
        return v.verifier(documents.stockage().lire(v.cleObjet()));
    }

    private static String sha256(byte[] contenu) {
        return HexFormat.of().formatHex(DeposerDocument.empreinte(contenu));
    }

}
