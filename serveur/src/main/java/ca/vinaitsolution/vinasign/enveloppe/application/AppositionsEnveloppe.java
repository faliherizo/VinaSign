package ca.vinaitsolution.vinasign.enveloppe.application;

import ca.vinaitsolution.vinasign.enveloppe.application.port.ChampsEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.application.port.LectureSaisies;
import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import ca.vinaitsolution.vinasign.enveloppe.domain.Apposition;
import ca.vinaitsolution.vinasign.enveloppe.domain.Champ;
import ca.vinaitsolution.vinasign.enveloppe.domain.Enveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.Initiales;
import ca.vinaitsolution.vinasign.enveloppe.domain.Signataire;
import ca.vinaitsolution.vinasign.enveloppe.domain.SignatureApposee;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Ce qui s'appose sur le document (VS-070) : pour une zone de signature ou d'initiales, l'acte de signer ; pour un autre
 * champ, la valeur saisie (vide : rien). Sert à la finalisation (tous les champs) et à la révision d'un signataire
 * (VS-130, ses seuls champs).
 */
public class AppositionsEnveloppe {

    static final CodeReferentiel TYPES_CHAMP = new CodeReferentiel("type-champ");

    private final ChampsEnveloppe champs;
    private final LectureSaisies saisies;
    private final StockageDocuments stockage;
    private final ExigerValeurReferentiel referentiel;

    public AppositionsEnveloppe(ChampsEnveloppe champs, LectureSaisies saisies, StockageDocuments stockage, ExigerValeurReferentiel referentiel) {
        this.champs = champs;
        this.saisies = saisies;
        this.stockage = stockage;
        this.referentiel = referentiel;
    }

    /** Appositions des champs retenus par le filtre, dans l'ordre des champs. */
    public List<Apposition> de(Enveloppe e, Predicate<Champ> retenus) {
        Map<UUID, SignatureApposee> signatures = saisies.signatures(e.id()).stream()
                .collect(Collectors.toMap(SignatureApposee::signataire, Function.identity()));
        Map<UUID, String> valeurs = saisies.valeurs(e.id());
        List<Apposition> appositions = new ArrayList<>();
        for (Champ c : champs.de(e.id()).stream().filter(retenus).toList()) {
            Map<String, String> type = referentiel.executer(TYPES_CHAMP, new CodeReferentiel(c.type())).attributs();
            if ("signature".equals(type.get("saisie"))) {
                Optional.ofNullable(signatures.get(c.signataire())).map(s -> acte(e, c, s, "initiales".equals(type.get("rendu")))).ifPresent(appositions::add);
            } else if (valeurs.containsKey(c.id())) {
                appositions.add(Apposition.texte(c, valeurs.get(c.id())));
            }
        }
        return appositions;
    }

    /** Initiales du nom tapé, sinon du signataire ; à défaut de nom, comme une zone de signature : image ou nom tapé. */
    private Apposition acte(Enveloppe e, Champ c, SignatureApposee s, boolean initiales) {
        String nom = s.dessinee() ? e.signataires().stream().filter(x -> x.id().equals(s.signataire())).map(Signataire::nom)
                .filter(Objects::nonNull).findFirst().orElse("") : s.nomSaisi();
        String lettres = initiales ? Initiales.de(nom) : "";
        if (!lettres.isEmpty()) {
            return Apposition.texte(c, lettres);
        }
        return s.dessinee() ? Apposition.image(c, stockage.lire(s.cleImage())) : Apposition.texte(c, s.nomSaisi());
    }
}
