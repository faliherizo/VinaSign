package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatAc;

class ConsulterPublicationsTest {

    private static final Instant FIN = Instant.parse("2037-01-01T00:00:00Z");
    private final ConsulterPublications publications = new ConsulterPublications(
            () -> List.of(new CertificatAc("signatures", new byte[] { 2 }, "CN=S", FIN),
                    new CertificatAc("racine", new byte[] { 1 }, "CN=R", FIN)),
            code -> Optional.ofNullable(Map.of("pc", new byte[] { 9 }).get(code)));

    @Test
    void les_certificats_d_ac_sont_listes_dans_l_ordre_de_leur_code() {
        assertThat(publications.certificatsAc()).extracting(CertificatAc::code).containsExactly("racine", "signatures");
    }

    @Test
    void un_certificat_ou_une_politique_se_trouve_par_son_code() {
        assertThat(publications.certificat("signatures")).hasValueSatisfying(der -> assertThat(der).containsExactly(2));
        assertThat(publications.certificat("absente")).isEmpty();
        assertThat(publications.politique("pc")).hasValueSatisfying(pdf -> assertThat(pdf).containsExactly(9));
        assertThat(publications.politique("dpc")).isEmpty();
    }
}
