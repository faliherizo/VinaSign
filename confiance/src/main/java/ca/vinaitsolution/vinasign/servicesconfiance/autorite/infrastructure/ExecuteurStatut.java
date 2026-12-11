package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RevoquerCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RevoquerCertificat.Cible;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.ExecuteurOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import java.math.BigInteger;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

/**
 * Changements de statut d'un certificat sous double contrôle (VS-156, VS-174) : chaque nature du référentiel des
 * opérations sensibles qui touche au statut a son exécuteur. Paramètres : {@code autorite} (code de l'AC émettrice),
 * {@code numero} (numéro de série hexadécimal) et, pour une révocation, {@code motif} (référentiel des motifs) et
 * {@code dateCompromission} (instant ISO 8601), exigée par un motif de compromission et refusée pour tout autre.
 */
public final class ExecuteurStatut implements ExecuteurOperation {

    private static final Pattern AUTORITE = Pattern.compile("[a-z0-9][a-z0-9-]{0,59}");
    private static final Pattern NUMERO = Pattern.compile("0*([1-9a-f][0-9a-f]{0,39})");

    private final String nature;
    private final BiConsumer<Cible, Map<String, String>> verification;
    private final Effet effet;

    @FunctionalInterface
    interface Effet {
        void appliquer(Cible cible, Map<String, String> parametres, String operation);
    }

    ExecuteurStatut(String nature, BiConsumer<Cible, Map<String, String>> verification, Effet effet) {
        this.nature = nature;
        this.verification = verification;
        this.effet = effet;
    }

    /** Révocation définitive (double contrôle d'après le référentiel). */
    public static ExecuteurOperation revocation(RevoquerCertificat statut) {
        return new ExecuteurStatut("revocation-certificat", (c, p) -> statut.verifierRevocation(c, p.get("motif"), compromission(p)),
                (c, p, o) -> statut.revoquer(c, p.get("motif"), compromission(p), o));
    }

    /** Suspension d'urgence (une personne d'après le référentiel). */
    public static ExecuteurOperation suspension(RevoquerCertificat statut) {
        return new ExecuteurStatut("suspension-certificat", (c, p) -> statut.verifierSuspension(c), (c, p, o) -> statut.suspendre(c, o));
    }

    /** Levée de la suspension (double contrôle d'après le référentiel). */
    public static ExecuteurOperation levee(RevoquerCertificat statut) {
        return new ExecuteurStatut("levee-suspension", (c, p) -> statut.verifierLevee(c), (c, p, o) -> statut.lever(c, o));
    }

    @Override
    public String nature() {
        return nature;
    }

    @Override
    public String objet(Map<String, String> parametres) {
        Cible cible = cible(parametres);
        return "certificat:" + cible.autorite() + "." + cible.numero().toString(16);
    }

    @Override
    public void verifier(OperationSensible operation) {
        verification.accept(cible(operation.parametres()), operation.parametres());
    }

    @Override
    public void executer(OperationSensible operation) {
        effet.appliquer(cible(operation.parametres()), operation.parametres(), operation.reference());
    }

    static Cible cible(Map<String, String> parametres) {
        String autorite = parametres.get("autorite");
        String numero = parametres.get("numero");
        if (autorite == null || !AUTORITE.matcher(autorite).matches()) {
            throw new IllegalArgumentException("Paramètre « autorite » absent ou invalide.");
        }
        if (numero == null || !NUMERO.matcher(numero).matches()) {
            throw new IllegalArgumentException("Paramètre « numero » absent ou invalide (hexadécimal minuscule, non nul).");
        }
        return new Cible(autorite, new BigInteger(numero, 16));
    }

    static Optional<Instant> compromission(Map<String, String> parametres) {
        String date = parametres.get("dateCompromission");
        if (date == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(date));
        } catch (DateTimeParseException illisible) {
            throw new IllegalArgumentException("Paramètre « dateCompromission » : instant ISO 8601 attendu.", illisible);
        }
    }
}
