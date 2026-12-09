package ca.vinaitsolution.vinasign.signature.application;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.TypeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.signature.application.port.Horodatage;
import ca.vinaitsolution.vinasign.signature.application.port.MesureHorodatages;
import ca.vinaitsolution.vinasign.signature.domain.QuotaHorodatageAtteint;
import ca.vinaitsolution.vinasign.support.ReferentielsEnMemoire;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-165 — horodatage d'une empreinte pour une application cliente : validation, quota du plan, comptage. */
class HorodaterEmpreinteTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-12-06T12:00:00Z"), ZoneOffset.UTC);
    private static final YearMonth MOIS = YearMonth.of(2026, 12);
    private static final String EMPREINTE = "ab".repeat(32);
    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.randomUUID());

    /** Mesure en mémoire : même contrat que l'adaptateur JDBC (réservation sous quota, libération jamais sous zéro). */
    private static final class MesureEnMemoire implements MesureHorodatages {
        final Map<YearMonth, Long> comptes = new HashMap<>();
        final List<OptionalLong> quotasRecus = new ArrayList<>();

        @Override
        public boolean reserver(IdentifiantOrganisation organisation, YearMonth mois, OptionalLong quota) {
            quotasRecus.add(quota);
            long c = comptes.getOrDefault(mois, 0L);
            if (quota.isPresent() && c >= quota.getAsLong()) {
                return false;
            }
            comptes.put(mois, c + 1);
            return true;
        }

        @Override
        public void liberer(IdentifiantOrganisation organisation, YearMonth mois) {
            comptes.computeIfPresent(mois, (m, c) -> Math.max(0, c - 1));
        }

        @Override
        public long compte(IdentifiantOrganisation organisation, YearMonth mois) {
            return comptes.getOrDefault(mois, 0L);
        }
    }

    private final MesureEnMemoire mesure = new MesureEnMemoire();
    private final List<byte[]> recues = new ArrayList<>();
    private final Horodatage.Jeton jeton = new Horodatage.Jeton(new byte[] {1, 2, 3}, Instant.parse("2026-12-06T12:00:01Z"), "2a");
    private final Horodatage tsa = e -> {
        recues.add(e);
        return jeton;
    };

    private static ReferentielsEnMemoire plans(Map<String, String> attributs) {
        ValeurReferentiel essai = new ValeurReferentiel(new CodeReferentiel("essai"), Libelles.de(Map.of("fr", "Essai")), 1, attributs, true);
        return new ReferentielsEnMemoire().avec(new TypeReferentiel(new CodeReferentiel("plan"), Libelles.de(Map.of("fr", "Plans")), List.of(essai)));
    }

    private HorodaterEmpreinte cas(Horodatage h, Optional<IdentifiantOrganisation> org, Optional<String> plan, Map<String, String> attributs) {
        return new HorodaterEmpreinte(h, mesure, () -> org,
                new HorodaterEmpreinte.Plans(o -> plan, new ExigerValeurReferentiel(plans(attributs))), HORLOGE);
    }

    private HorodaterEmpreinte avecQuota(long quota) {
        return cas(tsa, Optional.of(ORG), Optional.of("essai"), Map.of("horodatagesParMois", String.valueOf(quota)));
    }

    @Test
    void l_empreinte_est_transmise_en_binaire_et_le_jeton_compte_dans_le_mois() {
        assertSame(jeton, avecQuota(5).executer(EMPREINTE.toUpperCase()));
        assertArrayEquals(HexFormat.of().parseHex(EMPREINTE), recues.get(0));
        assertEquals(1, mesure.compte(ORG, MOIS));
        assertEquals(OptionalLong.of(5), mesure.quotasRecus.get(0));
    }

    @Test
    void une_empreinte_mal_formee_est_refusee_sans_appel_ni_comptage() {
        HorodaterEmpreinte cas = avecQuota(5);
        for (String invalide : new String[] {null, "", "ab".repeat(31), "zz".repeat(32), "ab".repeat(33)}) {
            assertThrows(IllegalArgumentException.class, () -> cas.executer(invalide), String.valueOf(invalide));
        }
        assertTrue(recues.isEmpty());
        assertTrue(mesure.comptes.isEmpty());
    }

    @Test
    void le_quota_atteint_refuse_sans_appeler_l_autorite() {
        HorodaterEmpreinte cas = avecQuota(2);
        cas.executer(EMPREINTE);
        cas.executer(EMPREINTE);
        QuotaHorodatageAtteint refus = assertThrows(QuotaHorodatageAtteint.class, () -> cas.executer(EMPREINTE));
        assertEquals("quota-horodatages-atteint", refus.type());
        assertEquals(2, recues.size());
        assertEquals(2, mesure.compte(ORG, MOIS));
    }

    @Test
    void un_echec_de_l_autorite_libere_la_reservation_et_remonte_tel_quel() {
        IllegalStateException panne = new IllegalStateException("aucune autorité");
        HorodaterEmpreinte cas = cas(e -> {
            throw panne;
        }, Optional.of(ORG), Optional.of("essai"), Map.of("horodatagesParMois", "1"));
        assertSame(panne, assertThrows(IllegalStateException.class, () -> cas.executer(EMPREINTE)));
        assertEquals(0, mesure.compte(ORG, MOIS));
    }

    @Test
    void sans_attribut_de_quota_ou_sans_plan_l_usage_est_sans_limite() {
        cas(tsa, Optional.of(ORG), Optional.of("essai"), Map.of()).executer(EMPREINTE);
        cas(tsa, Optional.of(ORG), Optional.empty(), Map.of()).executer(EMPREINTE);
        assertEquals(List.of(OptionalLong.empty(), OptionalLong.empty()), mesure.quotasRecus);
        assertEquals(2, mesure.compte(ORG, MOIS));
    }

    @Test
    void sans_organisation_courante_rien_n_est_horodate() {
        HorodaterEmpreinte cas = cas(tsa, Optional.empty(), Optional.of("essai"), Map.of());
        assertThrows(IllegalArgumentException.class, () -> cas.executer(EMPREINTE));
        assertThrows(IllegalArgumentException.class, () -> cas.usage(null));
        assertTrue(recues.isEmpty());
    }

    @Test
    void l_usage_rend_le_mois_demande_ou_le_mois_courant_avec_le_quota() {
        HorodaterEmpreinte cas = avecQuota(10);
        cas.executer(EMPREINTE);
        mesure.comptes.put(YearMonth.of(2026, 11), 7L);
        assertEquals(new HorodaterEmpreinte.Usage(MOIS, 1, OptionalLong.of(10)), cas.usage(null));
        assertEquals(new HorodaterEmpreinte.Usage(YearMonth.of(2026, 11), 7, OptionalLong.of(10)), cas.usage(YearMonth.of(2026, 11)));
        assertEquals(OptionalLong.empty(), cas(tsa, Optional.of(ORG), Optional.empty(), Map.of()).usage(MOIS).quota());
    }
}
