package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.CertificatEmis;
import java.util.List;

/** Lecture du registre des certificats émis par les AC Vina, par numéro de série (toutes AC confondues). */
public interface RegistreConfiance {

    /** @param numero forme du registre (hexadécimal minuscule) ; liste vide si aucun certificat ne le porte */
    List<CertificatEmis> rechercher(String numero);
}
