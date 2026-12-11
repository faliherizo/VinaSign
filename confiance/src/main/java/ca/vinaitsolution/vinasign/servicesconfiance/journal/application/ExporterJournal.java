package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.SceauExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import java.util.List;

/**
 * Export signé d'un extrait du journal (VS-155, format {@value #FORMAT}) : les entrées, les jetons d'ancrage des rangs
 * de l'extrait, la chaîne de la TSA, et le sceau, jeton VinaSign Time sur l'empreinte canonique de l'export. Aucune clé
 * nouvelle : le sceau est signé par la clé de la TSA, dans le module.
 */
public class ExporterJournal {

    public static final String FORMAT = "vinasign-journal-confiance/2";

    private final ConsulterJournal consulter;
    private final AncragesJournal ancrages;
    private final HorodatageJournal tsa;

    public ExporterJournal(ConsulterJournal consulter, AncragesJournal ancrages, HorodatageJournal tsa) {
        this.consulter = consulter;
        this.ancrages = ancrages;
        this.tsa = tsa;
    }

    public record Sceau(Empreinte empreinte, JetonHorodatage jeton) {
    }

    public record ExportSigne(List<Entree> entrees, VerificationChaine verification, List<Ancrage> ancrages, Sceau sceau,
                              List<byte[]> certificats) {
        public ExportSigne {
            entrees = List.copyOf(entrees);
            ancrages = List.copyOf(ancrages);
            certificats = List.copyOf(certificats);
        }
    }

    /** @throws HorodatageJournal.HorodatageIndisponible si VinaSign Time ne scelle pas l'export */
    public ExportSigne exporter(long depuis, int limite) {
        ConsulterJournal.Extrait extrait = consulter.extrait(depuis, limite);
        List<Entree> entrees = extrait.entrees();
        List<Ancrage> couvrants = entrees.isEmpty() ? List.of()
                : ancrages.entre(entrees.get(0).rang(), entrees.get(entrees.size() - 1).rang());
        Empreinte empreinte = SceauExport.empreinte(FORMAT, entrees, couvrants);
        return new ExportSigne(entrees, extrait.verification(), couvrants, new Sceau(empreinte, tsa.horodater(empreinte)),
                tsa.certificats());
    }
}
