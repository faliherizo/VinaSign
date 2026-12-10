package ca.vinaitsolution.vinasign.commun.domain;

/**
 * La signature personnelle ne peut pas être apposée maintenant (VS-130, VS-ADR-013) : vérification d'identité absente ou
 * plus assez fraîche ({@code verification-identite-perimee}), ou émission du certificat impossible
 * ({@code signature-personnelle-indisponible}). Rien n'est consigné comme signé ; le signataire peut réessayer.
 */
public class SignaturePersonnelleRefusee extends ErreurMetier {

    public static SignaturePersonnelleRefusee perimee() {
        return new SignaturePersonnelleRefusee(Nature.INTERDIT, "verification-identite-perimee",
                "La vérification d'identité est absente ou trop ancienne : la refaire avant de signer.");
    }

    public static SignaturePersonnelleRefusee indisponible() {
        return new SignaturePersonnelleRefusee(Nature.CONFLIT, "signature-personnelle-indisponible",
                "Le certificat personnel n'a pas pu être émis : réessayer après une nouvelle vérification d'identité.");
    }

    private SignaturePersonnelleRefusee(Nature nature, String type, String message) {
        super(nature, type, message);
    }
}
