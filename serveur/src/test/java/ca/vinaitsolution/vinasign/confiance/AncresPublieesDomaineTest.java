package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import ca.vinaitsolution.vinasign.confiance.domain.CodePublication;
import ca.vinaitsolution.vinasign.confiance.domain.FichierPublie;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/** VS-175 — ce que la page publique des ancres accepte d'un service distant : codes, adresses, empreintes. */
class AncresPublieesDomaineTest {

    private static final CodePublication RACINE = new CodePublication("racine");
    private static final FichierPublie FICHIER = new FichierPublie(URI.create("https://pki.exemple.ca/ac/racine.cer"), OptionalLong.of(512));
    private static final Instant FIN = Instant.parse("2046-12-18T00:00:00Z");
    private static final String EMPREINTE = "ab".repeat(32);

    @Test
    void un_code_publie_tient_dans_une_partie_de_chemin_sans_encodage() {
        assertEquals("a", new CodePublication("a").valeur());
        assertEquals("ac-2027", new CodePublication("ac-2027").toString());
        assertEquals(60, new CodePublication("a".repeat(60)).valeur().length());
        for (String refuse : new String[] {null, "", "-ac", "ac-", "AC", "a/b", "../x", "a.b", "a?b", "a%2F", "a".repeat(61)}) {
            assertThrows(IllegalArgumentException.class, () -> new CodePublication(refuse), String.valueOf(refuse));
        }
    }

    @Test
    void un_fichier_publie_a_une_adresse_http_absolue() {
        assertEquals(OptionalLong.empty(), new FichierPublie(URI.create("http://pki.exemple.ca/crl/a.crl"), OptionalLong.empty()).taille());
        assertThrows(NullPointerException.class, () -> new FichierPublie(null, OptionalLong.empty()));
        assertThrows(NullPointerException.class, () -> new FichierPublie(URI.create("https://pki.exemple.ca/a"), null));
        for (String refusee : new String[] {"/ac/racine.cer", "javascript:alert(1)", "ftp://pki.exemple.ca/a", "file:///etc/passwd"}) {
            assertThrows(IllegalArgumentException.class, () -> new FichierPublie(URI.create(refusee), OptionalLong.empty()), refusee);
        }
    }

    @Test
    void un_certificat_publie_a_un_nom_et_une_empreinte_sha256_normalisee() {
        AncresPubliees.Certificat c = new AncresPubliees.Certificat(RACINE, "Racine", EMPREINTE.toUpperCase(), FIN, FICHIER);
        assertEquals(EMPREINTE, c.empreinteSha256());
        for (String refusee : new String[] {null, "ab".repeat(31), "zz".repeat(32), "ab".repeat(33)}) {
            assertThrows(IllegalArgumentException.class, () -> new AncresPubliees.Certificat(RACINE, "Racine", refusee, FIN, FICHIER));
        }
        for (String nom : new String[] {null, " "}) {
            assertThrows(IllegalArgumentException.class, () -> new AncresPubliees.Certificat(RACINE, nom, EMPREINTE, FIN, FICHIER));
        }
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Certificat(null, "Racine", EMPREINTE, FIN, FICHIER));
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Certificat(RACINE, "Racine", EMPREINTE, null, FICHIER));
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Certificat(RACINE, "Racine", EMPREINTE, FIN, null));
    }

    @Test
    void revocations_et_politiques_portent_leur_code_et_leur_fichier() {
        Optional<Instant> prochaine = Optional.of(FIN);
        assertEquals(prochaine, new AncresPubliees.Revocation(RACINE, prochaine, FICHIER).prochaineMiseAJour());
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Revocation(null, prochaine, FICHIER));
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Revocation(RACINE, null, FICHIER));
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Revocation(RACINE, prochaine, null));
        Optional<String> v = Optional.of("1.0");
        Optional<LocalDate> d = Optional.of(LocalDate.of(2027, 5, 28));
        assertEquals(v, new AncresPubliees.Politique(RACINE, v, d, FICHIER).version());
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Politique(null, v, d, FICHIER));
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Politique(RACINE, null, d, FICHIER));
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Politique(RACINE, v, null, FICHIER));
        assertThrows(NullPointerException.class, () -> new AncresPubliees.Politique(RACINE, v, d, null));
    }

    @Test
    void les_listes_publiees_sont_figees() {
        List<AncresPubliees.Certificat> certificats = new ArrayList<>();
        AncresPubliees a = new AncresPubliees(certificats, List.of(), List.of());
        certificats.add(new AncresPubliees.Certificat(RACINE, "Racine", EMPREINTE, FIN, FICHIER));
        assertTrue(a.certificats().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> a.politiques().add(null));
    }
}
