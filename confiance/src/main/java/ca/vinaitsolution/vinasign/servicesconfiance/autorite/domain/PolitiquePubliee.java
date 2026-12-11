package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;

/**
 * Document de politique publié (VS-175, VS-200) : code de publication, version et date annoncées par le manifeste de
 * publication, empreinte SHA-256 et taille du PDF servi. Version et date sont absentes quand aucun manifeste ne les
 * atteste : la page publique ne les invente pas.
 */
public record PolitiquePubliee(String code, Optional<String> version, Optional<LocalDate> date, String empreinteSha256, long taille) {

    public PolitiquePubliee {
        PointsDePublication.exigerCode(code);
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(date, "date");
        if (empreinteSha256 == null || empreinteSha256.length() != 64 || !empreinteSha256.chars().allMatch(HexFormat::isHexDigit)) {
            throw new IllegalArgumentException("Empreinte SHA-256 attendue : 64 caractères hexadécimaux.");
        }
        if (taille <= 0) {
            throw new IllegalArgumentException("Politique publiée vide.");
        }
    }

    /** Le PDF, son empreinte calculée ici et sa taille ; version et date viennent du manifeste. */
    public static PolitiquePubliee de(String code, byte[] pdf, Optional<String> version, Optional<LocalDate> date) {
        return new PolitiquePubliee(code, version, date, HexFormat.of().formatHex(CertificatAc.condenseur("SHA-256").digest(pdf)), pdf.length);
    }
}
