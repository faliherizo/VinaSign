package ca.vinaitsolution.vinasign.etat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.etat.application.MesurerObjectifs;
import ca.vinaitsolution.vinasign.etat.application.dto.VueEtat;
import ca.vinaitsolution.vinasign.etat.application.port.MesureDisponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Disponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Intervalle;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.TypeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * VS-124 — seuls les objectifs dont les attributs disent « disponibilité », une période et une cible lisibles se mesurent ;
 * la mesure porte sur la période de l'objectif qui finit maintenant, avec la méthode de l'adaptateur.
 */
class MesurerObjectifsTest {

    private static final Instant T = Instant.parse("2026-11-22T12:00:00Z");
    private static final CodeReferentiel OBJECTIFS = new CodeReferentiel("objectif-service");

    private final Referentiels referentiels = mock(Referentiels.class);
    private final MesureDisponibilite mesure = mock(MesureDisponibilite.class);
    private final MesurerObjectifs objectifs = new MesurerObjectifs(referentiels, mesure);

    private static ValeurReferentiel objectif(String code, int ordre, Map<String, String> attributs) {
        return new ValeurReferentiel(new CodeReferentiel(code), Libelles.de(Map.of("fr", code)), ordre, attributs, true);
    }

    private static Map<String, String> dispo(String periode, String cible) {
        return Map.of("indicateur", "disponibilite", "periode", periode, "cible", cible);
    }

    private void publier(ValeurReferentiel... valeurs) {
        when(referentiels.type(OBJECTIFS)).thenReturn(Optional.of(new TypeReferentiel(OBJECTIFS, Libelles.de(Map.of("fr", "o")), List.of(valeurs))));
    }

    @Test
    void chaque_composant_recoit_sa_mesure_a_cote_de_la_cible() {
        publier(objectif("mensuel", 1, dispo("P30D", "99.8")), objectif("latence", 2, Map.of("cible", "300", "unite", "ms")));
        Intervalle trente = new Intervalle(T.minus(Duration.ofDays(30)), T);
        Intervalle sansDonnee = new Intervalle(T, T);
        when(mesure.methode()).thenReturn("methode-x");
        when(mesure.mesurer(List.of("api", "portail", "oublie"), trente)).thenReturn(Map.of(
                "api", new Disponibilite(trente, Duration.ofHours(1)),
                "portail", new Disponibilite(sansDonnee, Duration.ZERO)));

        List<VueEtat.VueMesure> vues = objectifs.mesurer(List.of("api", "portail", "oublie"), T);

        assertEquals(2, vues.size(), "la latence n'est pas mesurée ; un composant sans réponse de la source n'est pas inventé");
        VueEtat.VueMesure api = vues.get(0);
        assertEquals(new VueEtat.VueMesure("mensuel", "api", "P30D", "methode-x", trente.debut(), T, new BigDecimal("99.861"), true), api);
        assertEquals(new VueEtat.VueMesure("mensuel", "portail", "P30D", "methode-x", T, T, null, null), vues.get(1), "aucune donnée : ni mesure ni verdict");
    }

    @Test
    void une_mesure_sous_la_cible_le_dit() {
        publier(objectif("trimestriel", 1, dispo("P90D", "99.99")));
        Intervalle quatreVingtDix = new Intervalle(T.minus(Duration.ofDays(90)), T);
        when(mesure.mesurer(List.of("api"), quatreVingtDix)).thenReturn(Map.of("api", new Disponibilite(quatreVingtDix, Duration.ofHours(2))));
        assertEquals(false, objectifs.mesurer(List.of("api"), T).get(0).atteint());
    }

    @Test
    void un_objectif_mal_decrit_n_est_pas_mesure() {
        publier(objectif("sans-periode", 1, Map.of("indicateur", "disponibilite", "cible", "99")),
                objectif("periode-illisible", 2, dispo("trente jours", "99")),
                objectif("periode-nulle", 3, dispo("PT0S", "99")),
                objectif("periode-negative", 4, dispo("-P1D", "99")),
                objectif("sans-cible", 5, Map.of("indicateur", "disponibilite", "periode", "P30D")),
                objectif("cible-illisible", 6, dispo("P30D", "beaucoup")),
                objectif("autre-indicateur", 7, Map.of("indicateur", "latence", "periode", "P30D", "cible", "99")),
                new ValeurReferentiel(new CodeReferentiel("retire"), Libelles.de(Map.of("fr", "r")), 8, dispo("P30D", "99"), false));
        assertEquals(List.of(), objectifs.mesurer(List.of("api"), T));
        verify(mesure, never()).mesurer(any(), any());
    }

    @Test
    void sans_referentiel_des_objectifs_rien_n_est_mesure() {
        when(referentiels.type(OBJECTIFS)).thenReturn(Optional.empty());
        assertEquals(List.of(), objectifs.mesurer(List.of("api"), T));
        verify(mesure, never()).mesurer(eq(List.of("api")), any());
    }
}
