package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InventaireAutorites;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import java.util.List;

/**
 * État des AC pour la supervision du site (VS-153, VS-181) : chaque AC exploitée ou publiée, et la dernière CRL publiée
 * de chaque AC en ligne. Une AC en ligne qui n'a encore rien publié n'a pas de ligne de CRL.
 */
public class SuperviserAutorites {

    /** Dernière CRL publiée d'une AC. */
    public record CrlCourante(String autorite, CrlPubliee crl) {
    }

    public record Etat(List<InventaireAutorites.Autorite> autorites, List<CrlCourante> crl) {
    }

    private final InventaireAutorites inventaire;
    private final ArchiveCrl archive;

    public SuperviserAutorites(InventaireAutorites inventaire, ArchiveCrl archive) {
        this.inventaire = inventaire;
        this.archive = archive;
    }

    public Etat etat() {
        List<InventaireAutorites.Autorite> autorites = inventaire.autorites();
        List<CrlCourante> crl = autorites.stream().filter(InventaireAutorites.Autorite::enLigne)
                .flatMap(a -> archive.derniere(a.code()).map(c -> new CrlCourante(a.code(), c)).stream())
                .toList();
        return new Etat(autorites, crl);
    }
}
