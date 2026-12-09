package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.ArchiveCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.SignataireDuModule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.function.Supplier;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

/**
 * Dépose le procès-verbal ({@code proces-verbal.txt}) et sa signature CMS détachée par la clé de la cérémonie
 * ({@code proces-verbal.p7s}, certificat de la racine joint) : {@code openssl cms -verify} la contrôle. Les participants
 * signent en outre l'imprimé, qui porte l'empreinte affichée.
 */
public final class ArchivePvFichiers implements ArchiveCeremonie {

    public static final String TEXTE = "proces-verbal.txt";
    public static final String SIGNATURE = "proces-verbal.p7s";

    private final Path dossier;
    private final String condensat;
    private final Supplier<ActionsX509Ceremonie.Signataire> signataire;

    public ArchivePvFichiers(Path dossier, String condensat, Supplier<ActionsX509Ceremonie.Signataire> signataire) {
        this.dossier = dossier;
        this.condensat = condensat;
        this.signataire = signataire;
    }

    @Override
    public void deposer(ProcesVerbal pv) {
        byte[] texte = pv.texte().getBytes(StandardCharsets.UTF_8);
        try {
            ActionsX509Ceremonie.Signataire racine = signataire.get();
            CMSSignedDataGenerator generateur = new CMSSignedDataGenerator();
            generateur.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                    .build(new SignataireDuModule(racine.cle(), condensat), racine.certificat()));
            generateur.addCertificates(new JcaCertStore(List.of(racine.certificat())));
            byte[] signature = generateur.generate(new CMSProcessableByteArray(texte), false).getEncoded();
            Files.write(dossier.resolve(TEXTE), texte);
            Files.write(dossier.resolve(SIGNATURE), signature);
        } catch (IOException | GeneralSecurityException | OperatorCreationException | CMSException echec) {
            throw new IllegalStateException("Procès-verbal impossible à signer ou à déposer.", echec);
        }
    }
}
