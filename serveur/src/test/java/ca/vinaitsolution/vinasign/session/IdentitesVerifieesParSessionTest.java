package ca.vinaitsolution.vinasign.session;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteSignataire;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import ca.vinaitsolution.vinasign.session.application.IdentitesVerifieesParSession;
import ca.vinaitsolution.vinasign.session.application.port.VerificationsIdentite;
import ca.vinaitsolution.vinasign.session.domain.VerificationIdentite;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-130 — seule une vérification réussie, de ce signataire, conclue depuis au plus 15 minutes, permet d'émettre. */
class IdentitesVerifieesParSessionTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-10T12:00:00Z");
    private final UUID session = UUID.randomUUID();
    private final UUID signataire = UUID.randomUUID();
    private final IdentiteSignataire identite = new IdentiteSignataire(new IdentifiantOrganisation(UUID.randomUUID()), UUID.randomUUID(), signataire,
            session);

    private VerificationIdentite reussie(UUID qui, Instant fin, String methode) {
        return new VerificationIdentite(UUID.randomUUID(), session, qui, "fournisseur", "ref-" + fin, VerificationIdentite.Etat.REUSSIE, methode,
                "substantiel", fin.minusSeconds(60), fin);
    }

    private Optional<IdentiteVerifiee> fraiche(VerificationIdentite derniere) {
        VerificationsIdentite verifications = new VerificationsIdentite() {
            @Override
            public void ajouter(VerificationIdentite v) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void remplacer(VerificationIdentite v) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<VerificationIdentite> parId(UUID id) {
                return Optional.empty();
            }

            @Override
            public Optional<VerificationIdentite> parReference(String reference) {
                return Optional.empty();
            }

            @Override
            public Optional<VerificationIdentite> derniereReussie(UUID s) {
                assertEquals(session, s);
                return Optional.ofNullable(derniere);
            }

            @Override
            public Optional<UUID> organisationDe(String reference) {
                return Optional.empty();
            }
        };
        return new IdentitesVerifieesParSession(verifications, Clock.fixed(MAINTENANT, ZoneOffset.UTC), Duration.ofMinutes(15)).fraiche(identite);
    }

    @Test
    void une_verification_de_moins_de_15_minutes_est_retenue_avec_ses_codes() {
        IdentiteVerifiee v = fraiche(reussie(signataire, MAINTENANT.minus(Duration.ofMinutes(15)), "piece-identite")).orElseThrow();
        assertEquals("fournisseur", v.fournisseur());
        assertEquals("piece-identite", v.methode());
        assertEquals("substantiel", v.assurance());
        assertEquals(MAINTENANT.minus(Duration.ofMinutes(15)), v.verifieeLe());
    }

    @Test
    void trop_ancienne_d_un_autre_signataire_sans_methode_ou_absente_elle_ne_l_est_pas() {
        assertTrue(fraiche(reussie(signataire, MAINTENANT.minus(Duration.ofMinutes(15)).minusSeconds(1), "piece-identite")).isEmpty());
        assertTrue(fraiche(reussie(UUID.randomUUID(), MAINTENANT, "piece-identite")).isEmpty());
        assertTrue(fraiche(reussie(signataire, MAINTENANT, null)).isEmpty());
        assertTrue(fraiche(new VerificationIdentite(UUID.randomUUID(), session, signataire, "f", "r", VerificationIdentite.Etat.REUSSIE, "m", null,
                MAINTENANT, MAINTENANT)).isEmpty());
        assertTrue(fraiche(new VerificationIdentite(UUID.randomUUID(), session, signataire, "f", "r", VerificationIdentite.Etat.REUSSIE, "m", "a",
                MAINTENANT, null)).isEmpty());
        assertTrue(fraiche(null).isEmpty());
    }
}
