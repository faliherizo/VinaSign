package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.CeremonieDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ModeCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure.ArchivePvFichiers;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure.LancementCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.util.UUID;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;

/** VS-154 : la cérémonie conduite par l'outil, sur SoftHSM2. */
public class EtapesCeremonie {

    private CeremonieDEssai essai;
    private Path repetition;
    private ProcesVerbal pvRepetition;
    private ProcesVerbal pv;
    private final StringWriter annonces = new StringWriter();
    private LancementCeremonie.Arguments production;

    @Etantdonné("le script de création de la racine, ses participants et un module SoftHSM2")
    public void preparer() throws Exception {
        essai = new CeremonieDEssai();
        repetition = essai.dossier.resolve("repetition");
    }

    @Quand("la répétition à blanc est conduite")
    @Etantdonné("une répétition à blanc conduite")
    public void repeter() throws Exception {
        pvRepetition = LancementCeremonie.executer(essai.arguments("racine-" + UUID.randomUUID(), repetition, "repetition"),
                JetonSoftHsm.PIN.toCharArray(), CeremonieDEssai.console(annonces), essai.horloge);
        pv = pvRepetition;
    }

    @Alors("la racine, l'AC Signatures et la CRL de la racine sont déposées et se vérifient sous la racine")
    public void produits() throws Exception {
        X509Certificate racine = ChainePem.lire(repetition.resolve("racine.pem")).get(0);
        racine.verify(racine.getPublicKey());
        ChainePem.lire(repetition.resolve("ac-signatures.pem")).get(0).verify(racine.getPublicKey());
        X509CRL crl = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(Files.newInputStream(repetition.resolve("racine.crl")));
        crl.verify(racine.getPublicKey());
    }

    @Alors("le procès-verbal est signé par la clé de la racine et nomme chaque participant")
    public void procesVerbal() throws Exception {
        byte[] texte = Files.readAllBytes(repetition.resolve(ArchivePvFichiers.TEXTE));
        CMSSignedData signature = new CMSSignedData(new CMSProcessableByteArray(texte),
                Files.readAllBytes(repetition.resolve(ArchivePvFichiers.SIGNATURE)));
        X509Certificate racine = ChainePem.lire(repetition.resolve("racine.pem")).get(0);
        assertThat(signature.getSignerInfos().getSigners().iterator().next().verify(new JcaSimpleSignerInfoVerifierBuilder().build(racine)))
                .isTrue();
        assertThat(pv.participants()).extracting(p -> p.identifiant()).containsExactly("maitre", "officier", "temoin-1");
        assertThat(pv.mode()).isEqualTo(ModeCeremonie.REPETITION);
    }

    @Alors("la console a annoncé le refus « {}»")
    public void refusAnnonce(String refus) {
        assertThat(annonces.toString()).contains("Refusé : " + refus.strip());
    }

    @Quand("la production est lancée sans procès-verbal de répétition")
    public void productionSansRepetition() throws Exception {
        production = essai.arguments("racine-" + UUID.randomUUID(), essai.dossier.resolve("production"), "production");
    }

    @Alors("la cérémonie est refusée : « {}»")
    public void refusee(String motif) {
        assertThatThrownBy(() -> LancementCeremonie.executer(production, JetonSoftHsm.PIN.toCharArray(),
                CeremonieDEssai.console(new StringWriter()), essai.horloge)).hasMessage(motif.strip());
    }

    @Quand("la production est conduite avec le procès-verbal de cette répétition")
    public void produire() throws Exception {
        pv = LancementCeremonie.executer(essai.arguments("racine-" + UUID.randomUUID(), essai.dossier.resolve("production"), "production",
                "--repetition=" + repetition.resolve(ArchivePvFichiers.TEXTE)), JetonSoftHsm.PIN.toCharArray(),
                CeremonieDEssai.console(new StringWriter()), essai.horloge);
    }

    @Alors("le procès-verbal de production porte l'empreinte du script répété")
    public void empreinte() {
        assertThat(pv.mode()).isEqualTo(ModeCeremonie.PRODUCTION);
        assertThat(pv.empreinteScript()).isEqualTo(pvRepetition.empreinteScript());
    }
}
