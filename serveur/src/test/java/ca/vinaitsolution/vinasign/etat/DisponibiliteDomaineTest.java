package ca.vinaitsolution.vinasign.etat;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.etat.domain.Disponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Intervalle;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** VS-124 — disponibilité mesurée : indisponibilités bornées à la période, fusionnées, pourcentage tronqué, période sans donnée. */
class DisponibiliteDomaineTest {

    private static final Instant T = Instant.parse("2026-11-01T00:00:00Z");
    private static final Intervalle JOUR = new Intervalle(T, T.plus(Duration.ofDays(1)));

    private static Intervalle de(int debutMinutes, int finMinutes) {
        return new Intervalle(T.plus(Duration.ofMinutes(debutMinutes)), T.plus(Duration.ofMinutes(finMinutes)));
    }

    @Test
    void un_intervalle_a_un_debut_et_une_fin_qui_ne_le_precede_pas() {
        assertThrows(IllegalArgumentException.class, () -> new Intervalle(null, T));
        assertThrows(IllegalArgumentException.class, () -> new Intervalle(T, null));
        assertThrows(IllegalArgumentException.class, () -> new Intervalle(T, T.minusNanos(1)));
        assertEquals(Duration.ZERO, new Intervalle(T, T).duree());
        assertEquals(Duration.ofMinutes(30), de(10, 40).duree());
    }

    @Test
    void un_intervalle_se_borne_a_un_cadre() {
        Intervalle cadre = de(10, 20);
        assertEquals(Optional.of(de(10, 15)), de(0, 15).dans(cadre), "déborde avant");
        assertEquals(Optional.of(de(15, 20)), de(15, 30).dans(cadre), "déborde après");
        assertEquals(Optional.of(cadre), de(0, 30).dans(cadre), "englobe le cadre");
        assertEquals(Optional.of(de(12, 18)), de(12, 18).dans(cadre), "inclus");
        assertEquals(Optional.empty(), de(0, 10).dans(cadre), "se touchent seulement");
        assertEquals(Optional.empty(), de(25, 30).dans(cadre), "après");
        assertEquals(Optional.empty(), de(12, 12).dans(cadre), "vide");
    }

    @Test
    void les_intervalles_qui_se_chevauchent_ou_se_touchent_fusionnent() {
        assertEquals(List.of(), Intervalle.fusionner(List.of()));
        assertEquals(List.of(de(0, 30), de(40, 50)), Intervalle.fusionner(List.of(de(40, 50), de(10, 30), de(0, 20))), "chevauchement, ordre quelconque");
        assertEquals(List.of(de(0, 20)), Intervalle.fusionner(List.of(de(0, 10), de(10, 20))), "contigus");
        assertEquals(List.of(de(0, 30)), Intervalle.fusionner(List.of(de(0, 30), de(5, 10))), "inclus : la fin la plus tardive reste");
        assertEquals(List.of(de(0, 10), de(11, 20)), Intervalle.fusionner(List.of(de(11, 20), de(0, 10))), "disjoints");
    }

    @Test
    void sans_indisponibilite_la_disponibilite_est_entiere() {
        Disponibilite d = Disponibilite.sur(JOUR, List.of());
        assertEquals(Duration.ZERO, d.indisponible());
        assertEquals(Optional.of(new BigDecimal("100.000")), d.pourcentage());
        assertEquals(Optional.of(true), d.atteint(new BigDecimal("99.9")));
    }

    @Test
    void une_duree_ne_compte_qu_une_fois_et_seulement_dans_la_periode() {
        Intervalle avant = new Intervalle(T.minus(Duration.ofHours(1)), T.plus(Duration.ofMinutes(36)));
        Intervalle apres = new Intervalle(T.plus(Duration.ofDays(1)).minusSeconds(60), T.plus(Duration.ofDays(2)));
        Disponibilite d = Disponibilite.sur(JOUR, List.of(avant, de(30, 72), apres, new Intervalle(T.minus(Duration.ofDays(3)), T.minus(Duration.ofDays(2)))));
        assertEquals(Duration.ofMinutes(73), d.indisponible(), "0-72 fusionné, plus la dernière minute ; l'incident d'avant la période est ignoré");
        assertEquals(Optional.of(new BigDecimal("94.930")), d.pourcentage(), "1367 / 1440 = 94,9305… tronqué");
    }

    @Test
    void le_pourcentage_est_tronque_jamais_arrondi_a_la_hausse() {
        Intervalle periode = new Intervalle(T, T.plusSeconds(100_000));
        Disponibilite d = Disponibilite.sur(periode, List.of(new Intervalle(T, T.plusMillis(100_500))));
        assertEquals(Optional.of(new BigDecimal("99.899")), d.pourcentage(), "99,8995 % : tronqué, un arrondi le ferait passer à 99,900");
        assertEquals(Optional.of(false), d.atteint(new BigDecimal("99.9")));
        Disponibilite juste = Disponibilite.sur(periode, List.of(new Intervalle(T, T.plusSeconds(100))));
        assertEquals(Optional.of(new BigDecimal("99.900")), juste.pourcentage());
        assertEquals(Optional.of(true), juste.atteint(new BigDecimal("99.9")), "cible atteinte exactement");
        Disponibilite presque = Disponibilite.sur(periode, List.of(new Intervalle(T, T.plusNanos(1))));
        assertEquals(Optional.of(new BigDecimal("99.999")), presque.pourcentage(), "une nanoseconde suffit à ne pas afficher 100");
    }

    @Test
    void une_periode_nulle_n_a_aucune_donnee() {
        Disponibilite d = Disponibilite.sur(new Intervalle(T, T), List.of(de(0, 10)));
        assertEquals(Optional.empty(), d.pourcentage());
        assertEquals(Optional.empty(), d.atteint(BigDecimal.ONE));
    }

    @Test
    void une_disponibilite_incoherente_est_refusee() {
        assertThrows(IllegalArgumentException.class, () -> new Disponibilite(null, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new Disponibilite(JOUR, null));
        assertThrows(IllegalArgumentException.class, () -> new Disponibilite(JOUR, Duration.ofSeconds(-1)));
        assertThrows(IllegalArgumentException.class, () -> new Disponibilite(JOUR, Duration.ofDays(1).plusNanos(1)));
        assertEquals(Optional.of(new BigDecimal("0.000")), new Disponibilite(JOUR, Duration.ofDays(1)).pourcentage(), "panne de toute la période");
    }
}
