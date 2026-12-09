package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;

/** CRL courante d'une AC, servie telle que publiée (VS-175 : adresse portée par les certificats). */
public class LireCrl {

    private final ArchiveCrl archive;

    public LireCrl(ArchiveCrl archive) {
        this.archive = archive;
    }

    public Optional<byte[]> courante(String autorite) {
        return archive.courante(autorite);
    }
}
