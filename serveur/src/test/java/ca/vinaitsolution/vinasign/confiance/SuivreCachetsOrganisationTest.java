package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.domain.EvenementMetier;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.DemanderCachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.SuivreCachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.AlertesCachet;
import ca.vinaitsolution.vinasign.confiance.application.port.AutoriteEnregistrement;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetDevance;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.ModuleCachets;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * VS-171 — la tâche du cycle de vie, sur des doublures : dépôt, émission avec remplacement, refus signalé, renouvellement
 * avant l'échéance, alerte d'échéance, échec repris, passage concurrent écarté sans alerte.
 */
class SuivreCachetsOrganisationTest {

    private static final Instant T = Instant.parse("2026-12-01T00:00:00Z");
    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.randomUUID());

    /** Cachets en mémoire, avec la même règle d'avancement conditionnel que l'adaptateur JDBC. */
    static class Cachets implements CachetsOrganisation {
        final Map<UUID, CachetOrganisation> parId = new LinkedHashMap<>();

        @Override
        public void ajouter(CachetOrganisation c) {
            parId.put(c.id(), c);
        }

        @Override
        public void avancer(CachetOrganisation precedent, CachetOrganisation suivant) {
            if (parId.get(suivant.id()).etat() != precedent.etat()) {
                throw new CachetDevance();
            }
            parId.put(suivant.id(), suivant);
        }

        @Override
        public List<CachetOrganisation> parEtat(EtatCachet etat) {
            return parId.values().stream().filter(c -> c.etat() == etat).toList();
        }

        @Override
        public List<CachetOrganisation> emisSansSuccesseurAvant(Instant limite) {
            return parEtat(EtatCachet.EMIS).stream().filter(c -> !c.suivi().certificat().orElseThrow().expireLe().isAfter(limite))
                    .filter(c -> parId.values().stream().noneMatch(n -> n.organisation().equals(c.organisation()) && n.origine().le().isAfter(c.origine().le())))
                    .toList();
        }

        @Override
        public List<CachetOrganisation> emisDe(IdentifiantOrganisation organisation) {
            return parEtat(EtatCachet.EMIS).stream().filter(c -> c.organisation().equals(organisation)).toList();
        }
    }

    static final class Module implements ModuleCachets {
        final List<String> generees = new ArrayList<>();
        final Map<String, byte[]> installes = new HashMap<>();
        RuntimeException panne;

        @Override
        public byte[] demander(String etiquette, String sujet) {
            if (panne != null) {
                throw panne;
            }
            generees.add(etiquette);
            return ("csr:" + sujet).getBytes();
        }

        @Override
        public void installer(String etiquette, byte[] certificat) {
            installes.put(etiquette, certificat);
        }
    }

    static final class Autorite implements AutoriteEnregistrement {
        final Map<UUID, String> demandeurs = new LinkedHashMap<>();
        final Map<UUID, Avis> avis = new HashMap<>();

        @Override
        public UUID deposer(String sujet, byte[] demandePkcs10, String demandeur) {
            assertArrayEquals(("csr:" + sujet).getBytes(), demandePkcs10);
            UUID id = UUID.randomUUID();
            demandeurs.put(id, demandeur);
            avis.put(id, new EnAttente());
            return id;
        }

        @Override
        public Avis consulter(UUID demande) {
            return avis.get(demande);
        }
    }

    static final class Alertes implements AlertesCachet {
        final List<String> recues = new ArrayList<>();

        @Override
        public void echec(CachetOrganisation cachet, RuntimeException cause) {
            recues.add("echec:" + cachet.etat().code() + ":" + cause.getMessage());
        }

        @Override
        public void refuse(CachetOrganisation cachet) {
            recues.add("refus:" + cachet.etat().code() + ":" + cachet.suivi().motif().orElseThrow());
        }

        @Override
        public void echeance(CachetOrganisation cachet) {
            recues.add("echeance:" + cachet.id());
        }
    }

    private final Cachets cachets = new Cachets();
    private final Module module = new Module();
    private final Autorite autorite = new Autorite();
    private final Alertes alertes = new Alertes();
    private final AtomicInteger compteur = new AtomicInteger();
    private Instant maintenant = T;

    private SuivreCachetsOrganisation suivi() {
        Clock horloge = new Clock() {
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
                return maintenant;
            }
        };
        return new SuivreCachetsOrganisation(cachets, new SuivreCachetsOrganisation.Services(module, autorite), alertes,
                new SuivreCachetsOrganisation.Delais(Duration.ofDays(30), Duration.ofDays(7)),
                new SuivreCachetsOrganisation.Outils(() -> new UUID(0, compteur.incrementAndGet()), horloge));
    }

    private CachetOrganisation demander(String validateur) {
        Map<String, String> attributs = new HashMap<>(Map.of("courriel", "a@exemple.ca", "organisation", "Nord"));
        if (validateur != null) {
            attributs.put("validateur", validateur);
        }
        new DemanderCachetOrganisation(cachets, () -> new UUID(1, compteur.incrementAndGet()), Clock.fixed(maintenant, ZoneOffset.UTC))
                .recevoir(new EvenementMetier("organisation-inscrite", ORG, attributs));
        return cachets.parEtat(EtatCachet.A_DEPOSER).getLast();
    }

    private static CertificatCachet certificat(Instant expire) {
        return new CertificatCachet("2a", new byte[] {9}, expire);
    }

    @Test
    void l_inscription_d_une_organisation_demande_son_cachet_au_nom_de_son_validateur() {
        var abonne = new DemanderCachetOrganisation(cachets, UUID::randomUUID, Clock.systemUTC());
        assertTrue(abonne.concerne("organisation-inscrite"));
        assertFalse(abonne.concerne("inscription-a-confirmer"));
        CachetOrganisation c = demander("admin-plateforme-1");
        assertEquals(new CachetOrganisation.Origine(ORG, "CN=Nord,O=Nord,SERIALNUMBER=" + ORG.valeur(), "admin-plateforme-1", T), c.origine());
        assertEquals(EtatCachet.A_DEPOSER, c.etat());
        assertEquals(DemanderCachetOrganisation.DEMANDEUR_AUTOMATIQUE, demander(null).origine().demandeur(), "sans validation humaine");
        assertTrue(module.generees.isEmpty(), "rien n'est généré dans la transaction de l'inscription");
    }

    @Test
    void la_demande_deposee_est_emise_puis_renouvelee_avant_l_echeance_et_l_ancienne_remplacee() {
        CachetOrganisation c = demander("admin-1");
        SuivreCachetsOrganisation suivi = suivi();
        suivi.executer();
        assertEquals(List.of(c.etiquette()), module.generees);
        UUID depot = autorite.demandeurs.keySet().iterator().next();
        assertEquals("admin-1", autorite.demandeurs.get(depot));
        assertEquals(EtatCachet.DEPOSE, cachets.parId.get(c.id()).etat());
        assertEquals(depot, cachets.parId.get(c.id()).suivi().demande().orElseThrow());

        suivi.executer();
        assertEquals(EtatCachet.DEPOSE, cachets.parId.get(c.id()).etat(), "en attente de l'opérateur");

        CertificatCachet premier = certificat(T.plus(Duration.ofDays(31)));
        autorite.avis.put(depot, new AutoriteEnregistrement.Approuvee(premier));
        suivi.executer();
        assertEquals(EtatCachet.EMIS, cachets.parId.get(c.id()).etat());
        assertArrayEquals(premier.der(), module.installes.get(c.etiquette()));
        assertEquals(1, cachets.parId.size(), "hors du préavis : pas de renouvellement");

        maintenant = T.plus(Duration.ofDays(1));
        suivi.executer();
        CachetOrganisation renouvellement = cachets.parEtat(EtatCachet.A_DEPOSER).getFirst();
        assertEquals(new CachetOrganisation.Origine(ORG, c.origine().sujet(), SuivreCachetsOrganisation.DEMANDEUR_RENOUVELLEMENT, maintenant),
                renouvellement.origine());
        suivi.executer();
        assertEquals(1, cachets.parEtat(EtatCachet.A_DEPOSER).size() + cachets.parEtat(EtatCachet.DEPOSE).size(), "un seul renouvellement");
        assertEquals(SuivreCachetsOrganisation.DEMANDEUR_RENOUVELLEMENT, autorite.demandeurs.values().toArray()[1]);

        UUID depot2 = (UUID) autorite.demandeurs.keySet().toArray()[1];
        autorite.avis.put(depot2, new AutoriteEnregistrement.Approuvee(certificat(T.plus(Duration.ofDays(400)))));
        suivi.executer();
        assertEquals(EtatCachet.EMIS, cachets.parId.get(renouvellement.id()).etat());
        assertEquals(EtatCachet.REMPLACE, cachets.parId.get(c.id()).etat());
        assertTrue(alertes.recues.isEmpty(), alertes.recues.toString());
    }

    @Test
    void un_refus_est_enregistre_avec_son_motif_et_signale() {
        CachetOrganisation c = demander("admin-1");
        SuivreCachetsOrganisation suivi = suivi();
        suivi.executer();
        autorite.avis.put(cachets.parId.get(c.id()).suivi().demande().orElseThrow(), new AutoriteEnregistrement.Refusee("sujet-incorrect"));
        suivi.executer();
        assertEquals(EtatCachet.REFUSE, cachets.parId.get(c.id()).etat());
        assertEquals(List.of("refus:refuse:sujet-incorrect"), alertes.recues);
        suivi.executer();
        assertEquals(1, alertes.recues.size(), "un refus n'est signalé qu'une fois");
    }

    @Test
    void un_cachet_proche_de_l_echeance_sans_successeur_emis_est_signale_a_chaque_passage() {
        CachetOrganisation c = demander("admin-1");
        SuivreCachetsOrganisation suivi = suivi();
        suivi.executer();
        autorite.avis.put(cachets.parId.get(c.id()).suivi().demande().orElseThrow(), new AutoriteEnregistrement.Approuvee(certificat(T.plus(Duration.ofDays(7)))));
        suivi.executer();
        assertEquals(List.of("echeance:" + c.id()), alertes.recues);
        suivi.executer();
        assertEquals(List.of("echeance:" + c.id(), "echeance:" + c.id()), alertes.recues);
    }

    @Test
    void un_echec_est_signale_n_arrete_pas_les_autres_et_se_reprend() {
        CachetOrganisation a = demander("admin-1");
        module.panne = new IllegalStateException("module injoignable");
        SuivreCachetsOrganisation suivi = suivi();
        suivi.executer();
        assertEquals(List.of("echec:a-deposer:module injoignable"), alertes.recues);
        assertEquals(EtatCachet.A_DEPOSER, cachets.parId.get(a.id()).etat());
        module.panne = null;
        suivi.executer();
        assertEquals(EtatCachet.DEPOSE, cachets.parId.get(a.id()).etat(), "repris au passage suivant");
    }

    @Test
    void un_passage_concurrent_est_ecarte_sans_alerte() {
        CachetOrganisation c = demander("admin-1");
        cachets.parId.put(c.id(), c.deposer(UUID.randomUUID()));
        Cachets devancee = new Cachets() {
            @Override
            public List<CachetOrganisation> parEtat(EtatCachet etat) {
                return etat == EtatCachet.A_DEPOSER ? List.of(c) : List.of();
            }
        };
        devancee.parId.putAll(cachets.parId);
        new SuivreCachetsOrganisation(devancee, new SuivreCachetsOrganisation.Services(module, autorite), alertes,
                new SuivreCachetsOrganisation.Delais(Duration.ofDays(30), Duration.ofDays(7)),
                new SuivreCachetsOrganisation.Outils(UUID::randomUUID, Clock.fixed(T, ZoneOffset.UTC))).executer();
        assertTrue(alertes.recues.isEmpty(), "l'autre réplique a déjà déposé : rien à signaler");
    }
}
