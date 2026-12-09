package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Liste de confiance VinaSign à une version donnée (VS-190) : les seules ancres auxquelles la vérification fait
 * confiance. Chaque ajout ou retrait produit la version suivante ; la liste se reconstruit en rejouant l'historique,
 * qui seul est conservé.
 */
public final class ListeDeConfiance {

    private final long version;
    private final List<AncreDeConfiance> ancres;

    private ListeDeConfiance(long version, List<AncreDeConfiance> ancres) {
        this.version = version;
        this.ancres = List.copyOf(ancres);
    }

    public static ListeDeConfiance vide() {
        return new ListeDeConfiance(0, List.of());
    }

    /**
     * @throws HistoriqueIncoherent si une version manque ou se répète, ou si une modification ne s'applique pas
     */
    public static ListeDeConfiance rejouer(List<ModificationListe> historique) {
        ListeDeConfiance liste = vide();
        for (ModificationListe modification : historique) {
            if (modification.version() != liste.version + 1) {
                throw new HistoriqueIncoherent("version " + modification.version() + " après " + liste.version);
            }
            try {
                liste = modification.operation().appliquer(liste, modification.ancre());
            } catch (ModificationRefusee refus) {
                throw new HistoriqueIncoherent("version " + modification.version() + " : " + refus.getMessage());
            }
        }
        return liste;
    }

    public long version() {
        return version;
    }

    public List<AncreDeConfiance> ancres() {
        return ancres;
    }

    public boolean reconnait(EmpreinteAncre empreinte) {
        return ancres.stream().anyMatch(a -> a.empreinte().equals(empreinte));
    }

    /**
     * Modification qui produirait la version suivante ; la liste elle-même ne change pas.
     *
     * @throws ModificationRefusee si l'ancre est déjà présente (ajout) ou absente (retrait)
     */
    public ModificationListe modifier(OperationListe operation, AncreDeConfiance ancre, String motif, Acteur acteur,
                                      Instant le) {
        operation.appliquer(this, ancre);
        return new ModificationListe(version + 1, operation, ancre, motif, acteur, le);
    }

    /** @throws ModificationRefusee.AncreAbsente si aucune ancre de la liste ne porte cette empreinte */
    public AncreDeConfiance ancre(EmpreinteAncre empreinte) {
        return ancres.stream().filter(a -> a.empreinte().equals(empreinte)).findFirst()
                .orElseThrow(() -> new ModificationRefusee.AncreAbsente(empreinte));
    }

    ListeDeConfiance ajouter(AncreDeConfiance ancre) {
        if (reconnait(ancre.empreinte())) {
            throw new ModificationRefusee.AncreDejaPresente(ancre.empreinte());
        }
        List<AncreDeConfiance> suivantes = new ArrayList<>(ancres);
        suivantes.add(ancre);
        return new ListeDeConfiance(version + 1, suivantes);
    }

    ListeDeConfiance retirer(EmpreinteAncre empreinte) {
        if (!reconnait(empreinte)) {
            throw new ModificationRefusee.AncreAbsente(empreinte);
        }
        return new ListeDeConfiance(version + 1, ancres.stream().filter(a -> !a.empreinte().equals(empreinte)).toList());
    }

    /** Le rejeu de l'historique stocké échoue : la base a été altérée hors de l'application. */
    public static final class HistoriqueIncoherent extends IllegalStateException {
        public HistoriqueIncoherent(String detail) {
            super("Historique de la liste de confiance incohérent : " + detail + ".");
        }
    }
}
