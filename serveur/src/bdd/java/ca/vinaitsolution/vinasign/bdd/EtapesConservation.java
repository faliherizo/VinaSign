package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.enveloppe.application.PseudonymiserEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.application.port.ConservationEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import ca.vinaitsolution.vinasign.enveloppe.application.port.SuppressionDocuments;
import ca.vinaitsolution.vinasign.notification.application.PurgerBoitesEnvoi;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Conservation (VS-112) : la tâche passe « plus tard » par une horloge décalée. Elle ne voit que l'enveloppe du scénario,
 * pour ne pas pseudonymiser celles des autres scénarios de la même base ; adaptateurs, fonctions SQL et stockage sont réels.
 */
public class EtapesConservation {

    private static final long JOURS_PAR_AN = 366;

    @Autowired
    EtapesEnveloppe enveloppes;

    @Autowired
    ConservationEnveloppes conservation;

    @Autowired
    SuppressionDocuments suppression;

    @Autowired
    StockageDocuments stockage;

    @Autowired
    GenerateurIdentifiant identifiants;

    @Autowired
    PurgerBoitesEnvoi purge;

    private List<String> objets = List.of();
    private final List<UUID> courriels = new java.util.ArrayList<>();

    @Quand("la tâche de conservation passe {int} an(s) plus tard")
    public void passer(int ans) {
        UUID cible = UUID.fromString(enveloppes.enveloppe());
        objets = enveloppes.base().queryForList("SELECT cle_objet FROM version_document WHERE enveloppe_id = ?", String.class, cible);
        ConservationEnveloppes duScenario = new SeuleEnveloppe(conservation, cible);
        Clock plusTard = Clock.offset(Clock.systemUTC(), Duration.ofDays(JOURS_PAR_AN * ans));
        new PseudonymiserEnveloppes(duScenario, suppression, identifiants, plusTard, new PseudonymiserEnveloppes.Reglages(50, Duration.ofDays(1)))
                .executer();
    }

    @Quand("la tâche de conservation passe {int} ans plus tard alors que le stockage tient encore ses objets sous verrou")
    public void passerSousVerrou(int ans) {
        UUID cible = UUID.fromString(enveloppes.enveloppe());
        objets = enveloppes.base().queryForList("SELECT cle_objet FROM version_document WHERE enveloppe_id = ?", String.class, cible);
        SuppressionDocuments verrouille = cle -> {
            throw new SuppressionDocuments.ObjetVerrouille(cle, null);
        };
        Clock plusTard = Clock.offset(Clock.systemUTC(), Duration.ofDays(JOURS_PAR_AN * ans));
        new PseudonymiserEnveloppes(new SeuleEnveloppe(conservation, cible), verrouille, identifiants, plusTard,
                new PseudonymiserEnveloppes.Reglages(50, Duration.ofDays(1))).executer();
    }

    @Alors("chaque objet de l'enveloppe attend son prochain essai, un jour plus tard, et reste dans le stockage")
    public void reportes() {
        assertThat(objets).isNotEmpty();
        for (String cle : objets) {
            Map<String, Object> file = enveloppes.base().queryForMap(
                    "SELECT tentatives, prochain_essai > now() + interval '1 day' AS plus_tard FROM objet_a_supprimer WHERE cle_objet = ?", cle);
            assertThat(((Number) file.get("tentatives")).intValue()).isEqualTo(1);
            assertThat(file.get("plus_tard")).isEqualTo(Boolean.TRUE);
            assertThat(stockage.lire(cle)).as(cle).isNotEmpty();
        }
    }

    @Etantdonné("{string} conserve ses enveloppes pendant {string}")
    public void dureePropre(String organisation, String duree) {
        enveloppes.base().update("""
                INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs, tenant_id)
                SELECT t.id, 'enveloppe', '{"fr":"Enveloppe","en":"Envelope"}'::jsonb, 1, jsonb_build_object('duree', ?::text), ?
                FROM referentiel_type t WHERE t.code = 'duree-conservation'""", duree, enveloppes.organisation(organisation));
    }

    @Alors("les signataires de l'enveloppe gardent leur nom et leur courriel")
    public void intacts() {
        assertThat(signataires()).isNotEmpty().allSatisfy(s -> {
            assertThat((String) s.get("nom")).isNotBlank().doesNotStartWith("#");
            assertThat(s.get("courriel")).isNotNull();
        });
    }

    @Alors("les signataires de l'enveloppe ne sont plus désignés que par leur rang, sans courriel ni téléphone, et sa référence externe est effacée")
    public void pseudonymises() {
        assertThat(signataires()).isNotEmpty().allSatisfy(s -> {
            assertThat((String) s.get("nom")).isEqualTo("#" + s.get("ordre"));
            assertThat(s.get("courriel")).isNull();
            assertThat(s.get("sujet_externe")).isNull();
            assertThat(s.get("telephone_chiffre")).isNull();
        });
        Map<String, Object> e = enveloppes.base().queryForMap("SELECT reference_externe, pseudonymisee_le FROM enveloppe WHERE id = ?",
                UUID.fromString(enveloppes.enveloppe()));
        assertThat((String) e.get("reference_externe")).isEqualTo("#" + enveloppes.enveloppe());
        assertThat(e.get("pseudonymisee_le")).isNotNull();
    }

    @Alors("l'événement {string} clôt le journal de l'enveloppe")
    public void dernierEvenement(String type) {
        assertThat(enveloppes.base().queryForObject("SELECT type FROM evenement_enveloppe WHERE enveloppe_id = ? ORDER BY sequence DESC LIMIT 1",
                String.class, UUID.fromString(enveloppes.enveloppe()))).isEqualTo(type);
    }

    @Alors("les documents de l'enveloppe ont quitté le stockage")
    public void objetsSupprimes() {
        assertThat(objets).as("documents de l'enveloppe").isNotEmpty();
        for (String cle : objets) {
            assertThatThrownBy(() -> stockage.lire(cle)).as(cle).isInstanceOf(RuntimeException.class);
        }
        assertThat(enveloppes.base().queryForObject("SELECT count(*) FROM objet_a_supprimer WHERE tenant_id = ?", Long.class,
                enveloppes.organisation("Clinique A"))).isZero();
    }

    @Alors("l'enveloppe n'a été pseudonymisée qu'une fois")
    public void uneSeuleFois() {
        assertThat(enveloppes.base().queryForObject("SELECT count(*) FROM evenement_enveloppe WHERE enveloppe_id = ? AND type = 'enveloppe-pseudonymisee'",
                Long.class, UUID.fromString(enveloppes.enveloppe()))).isEqualTo(1L);
    }

    @Etantdonné("pour {string} un courriel envoyé il y a {int} jours et un autre envoyé hier")
    public void courrielsEnvoyes(String organisation, int jours) {
        Instant maintenant = Instant.now();
        courriels.add(courriel(organisation, maintenant.minus(Duration.ofDays(jours))));
        courriels.add(courriel(organisation, maintenant.minus(Duration.ofDays(1))));
    }

    @Quand("la purge des boîtes d'envoi passe")
    public void purger() {
        assertThat(purge.executer()).isPositive();
    }

    @Alors("seul le courriel envoyé hier reste dans la boîte d'envoi")
    public void seulHier() {
        assertThat(enveloppes.base().queryForList("SELECT id FROM courriel_sortant WHERE id IN (?, ?)", UUID.class, courriels.get(0), courriels.get(1)))
                .containsExactly(courriels.get(1));
    }

    private UUID courriel(String organisation, Instant envoye) {
        UUID id = UUID.randomUUID();
        enveloppes.base().update("""
                INSERT INTO courriel_sortant (id, tenant_id, destinataire, sujet, cree_le, prochaine_tentative, envoye_le)
                VALUES (?, ?, 'personne@exemple.ca', 'Essai de conservation', ?, ?, ?)""", id, enveloppes.organisation(organisation),
                Timestamp.from(envoye), Timestamp.from(envoye), Timestamp.from(envoye));
        return id;
    }

    private List<Map<String, Object>> signataires() {
        return enveloppes.base().queryForList("SELECT nom, ordre, courriel, sujet_externe, telephone_chiffre FROM signataire WHERE enveloppe_id = ?",
                UUID.fromString(enveloppes.enveloppe()));
    }

    /** Le port réel, restreint à l'enveloppe du scénario. */
    private record SeuleEnveloppe(ConservationEnveloppes port, UUID cible) implements ConservationEnveloppes {

        @Override
        public List<EnveloppeEchue> echues(Instant maintenant, int limite) {
            return port.echues(maintenant, Integer.MAX_VALUE).stream().filter(e -> e.enveloppe().equals(cible)).toList();
        }

        @Override
        public boolean pseudonymiser(ca.vinaitsolution.vinasign.enveloppe.domain.EvenementEnveloppe evenement) {
            return port.pseudonymiser(evenement);
        }

        @Override
        public List<String> objetsDus(Instant maintenant, int limite) {
            return port.objetsDus(maintenant, limite);
        }

        @Override
        public void objetSupprime(String cle) {
            port.objetSupprime(cle);
        }

        @Override
        public void reporter(String cle, Instant prochainEssai) {
            port.reporter(cle, prochainEssai);
        }
    }
}
