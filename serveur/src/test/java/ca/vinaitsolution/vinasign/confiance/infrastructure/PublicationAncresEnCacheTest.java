package ca.vinaitsolution.vinasign.confiance.infrastructure;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.confiance.application.port.PublicationAncres;
import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** VS-175 — la page publique ne se change pas en autant d'appels au service, et survit à une panne passagère. */
class PublicationAncresEnCacheTest {

    private static final Instant T0 = Instant.parse("2026-12-10T12:00:00Z");
    private static final Duration CINQ_MINUTES = Duration.ofMinutes(5);

    private final AtomicReference<Instant> maintenant = new AtomicReference<>(T0);
    private final Clock horloge = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return maintenant.get();
        }
    };
    private final AtomicInteger lectures = new AtomicInteger();
    private final AtomicBoolean panne = new AtomicBoolean();
    private final PublicationAncres source = () -> {
        lectures.incrementAndGet();
        if (panne.get()) {
            throw new IllegalStateException("service injoignable");
        }
        return Optional.of(new AncresPubliees(List.of(), List.of(), List.of()));
    };
    private final PublicationAncresEnCache cache = new PublicationAncresEnCache(source, CINQ_MINUTES, horloge);

    @Test
    void une_lecture_reussie_sert_jusqu_a_son_echeance_puis_le_service_est_relu() {
        Optional<AncresPubliees> premiere = cache.lire();
        maintenant.set(T0.plus(CINQ_MINUTES).minusSeconds(1));
        assertSame(premiere, cache.lire());
        assertEquals(1, lectures.get());
        maintenant.set(T0.plus(CINQ_MINUTES));
        cache.lire();
        assertEquals(2, lectures.get());
    }

    @Test
    void sans_lecture_reussie_l_indisponibilite_remonte() {
        panne.set(true);
        assertThrows(IllegalStateException.class, cache::lire);
        assertThrows(IllegalStateException.class, cache::lire, "rien n'est retenu d'un échec");
        assertEquals(2, lectures.get());
    }

    @Test
    void en_panne_la_derniere_lecture_reste_servie_et_le_service_n_est_retente_qu_a_l_echeance_suivante() {
        Optional<AncresPubliees> premiere = cache.lire();
        panne.set(true);
        maintenant.set(T0.plus(CINQ_MINUTES));
        assertSame(premiere, cache.lire());
        assertSame(premiere, cache.lire());
        assertEquals(2, lectures.get(), "un seul nouvel essai par échéance");
    }
}
