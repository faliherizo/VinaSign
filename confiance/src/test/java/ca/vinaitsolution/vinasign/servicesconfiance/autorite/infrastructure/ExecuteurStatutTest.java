package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RevoquerCertificat.Cible;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RevoquerCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import org.junit.jupiter.api.Test;

/** VS-174 — paramètres d'un changement de statut : AC et numéro de série contraints, objet normalisé. */
class ExecuteurStatutTest {

    @Test
    void la_cible_est_lue_et_l_objet_normalise() {
        assertThat(ExecuteurStatut.cible(Map.of("autorite", "signatures", "numero", "001f"))).isEqualTo(new Cible("signatures", BigInteger.valueOf(0x1f)));
        assertThat(ExecuteurStatut.cible(Map.of("autorite", "a", "numero", "f".repeat(40))).numero()).isEqualTo(new BigInteger("f".repeat(40), 16));
        assertThat(ExecuteurStatut.revocation(null).objet(Map.of("autorite", "signatures", "numero", "0a"))).isEqualTo("certificat:signatures.a");
        assertThat(ExecuteurStatut.revocation(null).nature()).isEqualTo("revocation-certificat");
        assertThat(ExecuteurStatut.suspension(null).nature()).isEqualTo("suspension-certificat");
        assertThat(ExecuteurStatut.levee(null).nature()).isEqualTo("levee-suspension");
    }

    @Test
    void une_cible_absente_ou_mal_formee_est_refusee() {
        String autorite = "Paramètre « autorite » absent ou invalide.";
        String numero = "Paramètre « numero » absent ou invalide (hexadécimal minuscule, non nul).";
        assertThatThrownBy(() -> ExecuteurStatut.cible(Map.of("numero", "1f"))).hasMessage(autorite);
        assertThatThrownBy(() -> ExecuteurStatut.cible(Map.of("autorite", "Signatures", "numero", "1f"))).hasMessage(autorite);
        assertThatThrownBy(() -> ExecuteurStatut.cible(Map.of("autorite", "a".repeat(61), "numero", "1f"))).hasMessage(autorite);
        assertThatThrownBy(() -> ExecuteurStatut.cible(Map.of("autorite", "signatures"))).hasMessage(numero);
        assertThatThrownBy(() -> ExecuteurStatut.cible(Map.of("autorite", "signatures", "numero", "0"))).hasMessage(numero);
        assertThatThrownBy(() -> ExecuteurStatut.cible(Map.of("autorite", "signatures", "numero", "1F"))).hasMessage(numero);
        assertThatThrownBy(() -> ExecuteurStatut.cible(Map.of("autorite", "signatures", "numero", "f".repeat(41)))).hasMessage(numero);
        Map<String, String> vide = new HashMap<>();
        assertThatThrownBy(() -> ExecuteurStatut.cible(vide)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void chaque_nature_verifie_puis_execute_par_le_bon_changement_de_statut() {
        RevoquerCertificat statut = mock(RevoquerCertificat.class);
        Cible cible = new Cible("signatures", BigInteger.valueOf(0x1f));
        OperationSensible operation = mock(OperationSensible.class);
        when(operation.parametres()).thenReturn(Map.of("autorite", "signatures", "numero", "1f", "motif", "compromission-cle"));
        when(operation.reference()).thenReturn("operation:o1");

        ExecuteurStatut.suspension(statut).verifier(operation);
        verify(statut).verifierSuspension(cible);
        ExecuteurStatut.suspension(statut).executer(operation);
        verify(statut).suspendre(cible, "operation:o1");
        ExecuteurStatut.levee(statut).verifier(operation);
        verify(statut).verifierLevee(cible);
        ExecuteurStatut.levee(statut).executer(operation);
        verify(statut).lever(cible, "operation:o1");
        ExecuteurStatut.revocation(statut).verifier(operation);
        verify(statut).verifierRevocation(cible, "compromission-cle", Optional.empty());
        ExecuteurStatut.revocation(statut).executer(operation);
        verify(statut).revoquer(cible, "compromission-cle", Optional.empty(), "operation:o1");
        verifyNoMoreInteractions(statut);
    }
}
