package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.PolitiquesPubliees;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PointsDePublication;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiquePubliee;

/**
 * Documents de politique lus au démarrage : seul un PDF est publié (signature {@code %PDF-}), pour qu'un fichier
 * déposé par erreur (configuration, clé) ne soit jamais servi au public. Version et date de chaque document viennent du
 * manifeste de publication posé à côté de lui ({@link ManifestePolitiques}), s'il y en a un.
 */
public final class PolitiquesSurDisque implements PolitiquesPubliees {

    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final Map<String, byte[]> documents;
    private final List<PolitiquePubliee> inventaire;

    public PolitiquesSurDisque(Map<String, Path> fichiers) throws IOException {
        Map<String, byte[]> lus = new HashMap<>();
        List<PolitiquePubliee> publiees = new ArrayList<>();
        for (Map.Entry<String, Path> fichier : fichiers.entrySet()) {
            byte[] contenu = lirePdf(fichier.getKey(), fichier.getValue());
            String code = PointsDePublication.exigerCode(fichier.getKey());
            lus.put(code, contenu);
            publiees.add(decrire(code, fichier.getValue(), contenu));
        }
        this.documents = Map.copyOf(lus);
        this.inventaire = List.copyOf(publiees);
    }

    private static byte[] lirePdf(String code, Path fichier) throws IOException {
        byte[] contenu = Files.readAllBytes(fichier);
        if (contenu.length < PDF.length || !Arrays.equals(contenu, 0, PDF.length, PDF, 0, PDF.length)) {
            throw new IllegalStateException("La politique « " + code + " » n'est pas un PDF.");
        }
        return contenu;
    }

    private static PolitiquePubliee decrire(String code, Path fichier, byte[] contenu) throws IOException {
        PolitiquePubliee sansManifeste = PolitiquePubliee.de(code, contenu, Optional.empty(), Optional.empty());
        Path dossier = fichier.toAbsolutePath().getParent();
        return ManifestePolitiques.du(dossier).mention(fichier.getFileName().toString(), sansManifeste.empreinteSha256())
                .map(m -> PolitiquePubliee.de(code, contenu, Optional.of(m.version()), m.date())).orElse(sansManifeste);
    }

    @Override
    public Optional<byte[]> document(String code) {
        return Optional.ofNullable(documents.get(code)).map(byte[]::clone);
    }

    @Override
    public List<PolitiquePubliee> inventaire() {
        return inventaire;
    }
}
