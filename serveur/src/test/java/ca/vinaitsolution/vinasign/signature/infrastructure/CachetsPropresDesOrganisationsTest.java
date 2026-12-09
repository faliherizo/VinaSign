package ca.vinaitsolution.vinasign.signature.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import ca.vinaitsolution.vinasign.signature.application.port.CachetsDesOrganisations;
import ca.vinaitsolution.vinasign.signature.application.port.CleDeSignature;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.signature.domain.AlgorithmeSignature;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** VS-171 : le cachet propre d'une organisation servie par la plateforme passe avant celui du fournisseur. */
class CachetsPropresDesOrganisationsTest {

    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.randomUUID());
    private static final X509Certificate CERTIFICAT = Certificats.pour(Certificats.paire("EC").getPublic());

    private final Cachet duFournisseur = mock(Cachet.class);
    private final Cachet propre = mock(Cachet.class);
    private final CachetsDesOrganisations parFournisseur = organisation -> duFournisseur;
    private final CachetsEmis emis = mock(CachetsEmis.class);
    private final AtomicReference<CleDeSignature> cle = new AtomicReference<>();

    private CachetsPropresDesOrganisations cachets(String adaptateur) {
        return new CachetsPropresDesOrganisations(parFournisseur, organisation -> adaptateur,
                new CachetsPropresDesOrganisations.Propres(emis, "vina", c -> {
                    cle.set(c);
                    return propre;
                }));
    }

    @Test
    void une_organisation_servie_par_un_tiers_garde_le_cachet_de_son_fournisseur() {
        assertThat(cachets("partenaire").de(ORG)).isSameAs(duFournisseur);
        verifyNoInteractions(emis);
    }

    @Test
    void tant_que_son_cachet_n_est_pas_emis_l_organisation_signe_avec_celui_de_la_plateforme() {
        when(emis.de(ORG)).thenReturn(Optional.empty());
        assertThat(cachets("vina").de(ORG)).isSameAs(duFournisseur);
    }

    @Test
    void son_cachet_emis_signe_en_son_nom_par_la_cle_du_module() {
        CachetsEmis.CachetEmis sien = mock(CachetsEmis.CachetEmis.class);
        when(sien.chaine()).thenReturn(List.of(CERTIFICAT));
        when(sien.signerEmpreinte(new byte[32])).thenReturn(new byte[] {7});
        when(emis.de(ORG)).thenReturn(Optional.of(sien));

        assertThat(cachets("vina").de(ORG)).isSameAs(propre);

        assertThat(cle.get().algorithme()).isEqualTo(AlgorithmeSignature.ECDSA_SHA256);
        assertThat(cle.get().chaine()).containsExactly(CERTIFICAT);
        assertThat(cle.get().signerEmpreinte(new byte[32])).containsExactly(7);
    }
}
