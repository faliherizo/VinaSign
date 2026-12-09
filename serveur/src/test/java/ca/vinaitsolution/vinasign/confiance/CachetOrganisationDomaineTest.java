package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation.Origine;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation.Suivi;
import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import ca.vinaitsolution.vinasign.confiance.domain.SujetCachet;
import ca.vinaitsolution.vinasign.confiance.domain.TransitionCachetRefusee;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.junit.jupiter.api.Test;

/** VS-171 — cycle de vie du cachet d'une organisation : chaque étape depuis la précédente seulement ; sujet sans injection. */
class CachetOrganisationDomaineTest {

    private static final Instant T = Instant.parse("2026-12-01T00:00:00Z");
    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.fromString("00000000-0000-0000-0000-0000000000a1"));
    private static final CertificatCachet CERTIFICAT = new CertificatCachet("1f", new byte[] {1, 2}, T.plus(Duration.ofDays(30)));

    private static CachetOrganisation demande() {
        return CachetOrganisation.demander(UUID.randomUUID(), new Origine(ORG, "CN=Nord", "admin-1", T));
    }

    @Test
    void le_cachet_avance_de_la_demande_a_l_emission_puis_au_remplacement() {
        CachetOrganisation c = demande();
        assertEquals(EtatCachet.A_DEPOSER, c.etat());
        assertEquals(Suivi.VIDE, c.suivi());
        assertEquals("cachet-" + c.id(), c.etiquette());
        assertEquals(ORG, c.organisation());
        UUID depot = UUID.randomUUID();
        CachetOrganisation depose = c.deposer(depot);
        assertEquals(EtatCachet.DEPOSE, depose.etat());
        assertEquals(Optional.of(depot), depose.suivi().demande());
        CachetOrganisation emis = depose.emettre(CERTIFICAT);
        assertEquals(EtatCachet.EMIS, emis.etat());
        assertEquals(Optional.of(depot), emis.suivi().demande(), "le numéro de dépôt reste");
        assertEquals(Optional.of(CERTIFICAT), emis.suivi().certificat());
        CachetOrganisation remplace = emis.remplacer();
        assertEquals(EtatCachet.REMPLACE, remplace.etat());
        assertEquals(emis.suivi(), remplace.suivi());
        assertEquals(c.origine(), remplace.origine());
        CachetOrganisation refuse = c.deposer(depot).refuser("sujet-incorrect");
        assertEquals(EtatCachet.REFUSE, refuse.etat());
        assertEquals(Optional.of("sujet-incorrect"), refuse.suivi().motif());
        assertEquals(Optional.of(depot), refuse.suivi().demande());
        assertTrue(refuse.suivi().certificat().isEmpty());
    }

    @Test
    void aucune_etape_n_est_sautee_ni_rejouee() {
        CachetOrganisation c = demande();
        TransitionCachetRefusee e = assertThrows(TransitionCachetRefusee.class, () -> c.emettre(CERTIFICAT));
        assertEquals("Cachet à l'état « a-deposer » : l'étape exige « depose ».", e.getMessage());
        assertThrows(TransitionCachetRefusee.class, () -> c.refuser("m"));
        assertThrows(TransitionCachetRefusee.class, c::remplacer);
        assertThrows(TransitionCachetRefusee.class, () -> c.renouvellement(UUID.randomUUID(), "p", T));
        CachetOrganisation depose = c.deposer(UUID.randomUUID());
        assertThrows(TransitionCachetRefusee.class, () -> depose.deposer(UUID.randomUUID()));
        assertThrows(TransitionCachetRefusee.class, () -> depose.emettre(CERTIFICAT).emettre(CERTIFICAT));
    }

    @Test
    void l_echeance_compte_a_partir_du_preavis_et_seul_un_cachet_emis_y_arrive() {
        CachetOrganisation emis = demande().deposer(UUID.randomUUID()).emettre(CERTIFICAT);
        Duration preavis = Duration.ofDays(7);
        Instant limite = CERTIFICAT.expireLe().minus(preavis);
        assertFalse(emis.estAEcheance(limite.minusMillis(1), preavis));
        assertTrue(emis.estAEcheance(limite, preavis), "à l'instant du préavis");
        assertTrue(emis.estAEcheance(CERTIFICAT.expireLe().plusSeconds(1), preavis), "déjà échu");
        assertFalse(emis.remplacer().estAEcheance(limite, preavis), "un cachet remplacé n'est plus suivi");
        assertFalse(demande().estAEcheance(limite, preavis));
    }

    @Test
    void le_renouvellement_garde_l_organisation_et_le_sujet_avec_une_cle_neuve() {
        CachetOrganisation emis = demande().deposer(UUID.randomUUID()).emettre(CERTIFICAT);
        UUID nouveau = UUID.randomUUID();
        CachetOrganisation suivant = emis.renouvellement(nouveau, "plateforme-renouvellement", T.plusSeconds(5));
        assertEquals(nouveau, suivant.id());
        assertEquals(EtatCachet.A_DEPOSER, suivant.etat());
        assertEquals(new Origine(ORG, "CN=Nord", "plateforme-renouvellement", T.plusSeconds(5)), suivant.origine());
        assertNotEquals(emis.etiquette(), suivant.etiquette());
    }

    @Test
    void une_demande_incomplete_est_refusee() {
        assertThrows(NullPointerException.class, () -> new Origine(null, "CN=a", "d", T));
        assertThrows(NullPointerException.class, () -> new Origine(ORG, "CN=a", "d", null));
        assertThrows(IllegalArgumentException.class, () -> new Origine(ORG, null, "d", T));
        assertThrows(IllegalArgumentException.class, () -> new Origine(ORG, " ", "d", T));
        assertThrows(IllegalArgumentException.class, () -> new Origine(ORG, "CN=a", null, T));
        assertThrows(IllegalArgumentException.class, () -> new Origine(ORG, "CN=a", " ", T));
        assertThrows(NullPointerException.class, () -> new Suivi(null, Optional.empty(), Optional.empty()));
        assertThrows(NullPointerException.class, () -> new Suivi(Optional.empty(), null, Optional.empty()));
        assertThrows(NullPointerException.class, () -> new Suivi(Optional.empty(), Optional.empty(), null));
        Origine o = new Origine(ORG, "CN=a", "d", T);
        assertThrows(NullPointerException.class, () -> new CachetOrganisation(null, o, EtatCachet.A_DEPOSER, Suivi.VIDE));
        assertThrows(NullPointerException.class, () -> new CachetOrganisation(UUID.randomUUID(), null, EtatCachet.A_DEPOSER, Suivi.VIDE));
        assertThrows(NullPointerException.class, () -> new CachetOrganisation(UUID.randomUUID(), o, null, Suivi.VIDE));
        assertThrows(NullPointerException.class, () -> new CachetOrganisation(UUID.randomUUID(), o, EtatCachet.A_DEPOSER, null));
    }

    @Test
    void le_certificat_est_valide_et_ne_se_modifie_pas_de_l_exterieur() {
        byte[] der = {7, 8};
        CertificatCachet c = new CertificatCachet("0a", der, T);
        der[0] = 0;
        assertEquals(7, c.der()[0], "copie à la construction");
        c.der()[1] = 0;
        assertEquals(8, c.der()[1], "copie à la lecture");
        assertThrows(IllegalArgumentException.class, () -> new CertificatCachet(null, der, T));
        assertThrows(IllegalArgumentException.class, () -> new CertificatCachet("0A", der, T), "hexadécimal minuscule");
        assertThrows(IllegalArgumentException.class, () -> new CertificatCachet("", der, T));
        assertThrows(IllegalArgumentException.class, () -> new CertificatCachet("a".repeat(41), der, T));
        new CertificatCachet("a".repeat(40), der, T);
        assertThrows(NullPointerException.class, () -> new CertificatCachet("0a", der, null));
        assertThrows(IllegalArgumentException.class, () -> new CertificatCachet("0a", null, T));
        assertThrows(IllegalArgumentException.class, () -> new CertificatCachet("0a", new byte[0], T));
    }

    @Test
    void les_etats_se_lisent_par_leur_code() {
        for (EtatCachet e : EtatCachet.values()) {
            assertEquals(e, EtatCachet.deCode(e.code()));
        }
        assertEquals("a-deposer", EtatCachet.A_DEPOSER.code());
        assertEquals("remplace", EtatCachet.REMPLACE.code());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EtatCachet.deCode("inconnu"));
        assertEquals("État de cachet inconnu : inconnu.", e.getMessage());
    }

    @Test
    void le_sujet_porte_le_nom_echappe_et_l_identifiant_de_l_organisation() {
        assertEquals("CN=Clinique Nord,O=Clinique Nord,SERIALNUMBER=" + ORG.valeur(), SujetCachet.de("  Clinique Nord ", ORG));
        String sujet = SujetCachet.de("#A,B+C\"D\\E<F>G;H=I", ORG);
        assertEquals("CN=\\#A\\,B\\+C\\\"D\\\\E\\<F\\>G\\;H\\=I,O=\\#A\\,B\\+C\\\"D\\\\E\\<F\\>G\\;H\\=I,SERIALNUMBER=" + ORG.valeur(), sujet);
        X500Name lu = new X500Name(sujet);
        assertEquals(3, lu.getRDNs().length, "aucun attribut ajouté par le nom");
        assertEquals("#A,B+C\"D\\E<F>G;H=I", lu.getRDNs(BCStyle.CN)[0].getFirst().getValue().toString());
        assertEquals("A#", SujetCachet.de("A#", ORG).substring(3, 5), "# n'est échappé qu'en tête");
        assertThrows(IllegalArgumentException.class, () -> SujetCachet.de(null, ORG));
        assertThrows(IllegalArgumentException.class, () -> SujetCachet.de("  ", ORG));
    }

    @Test
    void un_nom_trop_long_est_tronque_a_64_caracteres_sans_couper_un_caractere() {
        assertEquals("a".repeat(64), new X500Name(SujetCachet.de("a".repeat(64), ORG)).getRDNs(BCStyle.CN)[0].getFirst().getValue().toString());
        assertEquals("a".repeat(64), new X500Name(SujetCachet.de("a".repeat(65), ORG)).getRDNs(BCStyle.O)[0].getFirst().getValue().toString());
        String emoji = "😀";
        assertEquals("b".repeat(62) + emoji, new X500Name(SujetCachet.de("b".repeat(62) + emoji + "c", ORG)).getRDNs(BCStyle.CN)[0].getFirst().getValue()
                .toString(), "le caractère tient entier dans la borne");
        String long_ = "b".repeat(63) + emoji + "c";
        assertEquals("b".repeat(63), new X500Name(SujetCachet.de(long_, ORG)).getRDNs(BCStyle.CN)[0].getFirst().getValue().toString());
        assertEquals("d".repeat(62), new X500Name(SujetCachet.de("d".repeat(62) + "  e", ORG)).getRDNs(BCStyle.CN)[0].getFirst().getValue().toString(),
                "pas d'espace final après la coupe");
    }
}
