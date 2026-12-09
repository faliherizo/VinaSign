package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.PolitiquesPubliees;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PointsDePublication;

/**
 * Documents de politique lus au démarrage : seul un PDF est publié (signature {@code %PDF-}), pour qu'un fichier
 * déposé par erreur (configuration, clé) ne soit jamais servi au public.
 */
public final class PolitiquesSurDisque implements PolitiquesPubliees {

    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final Map<String, byte[]> documents;

    public PolitiquesSurDisque(Map<String, Path> fichiers) throws IOException {
        Map<String, byte[]> lus = new HashMap<>();
        for (Map.Entry<String, Path> fichier : fichiers.entrySet()) {
            byte[] contenu = Files.readAllBytes(fichier.getValue());
            if (contenu.length < PDF.length || !Arrays.equals(contenu, 0, PDF.length, PDF, 0, PDF.length)) {
                throw new IllegalStateException("La politique « " + fichier.getKey() + " » n'est pas un PDF.");
            }
            lus.put(PointsDePublication.exigerCode(fichier.getKey()), contenu);
        }
        this.documents = Map.copyOf(lus);
    }

    @Override
    public Optional<byte[]> document(String code) {
        return Optional.ofNullable(documents.get(code)).map(byte[]::clone);
    }
}
