package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.ProfilConfigure;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.ProfilsDeConfiguration;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.Participant;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ScriptCeremonie;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.ValueInstantiationException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;

/**
 * Documents d'entrée de la cérémonie, sur le poste hors ligne : script et participants (JSON), profils de certificat
 * (YAML, même clé que la configuration du service), procès-verbal de la répétition, certificat de racine existant.
 */
public final class DocumentsCeremonie {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PROFILS = "vinasign.confiance.autorite.profils";

    private DocumentsCeremonie() {
    }

    public static ScriptCeremonie script(Path fichier) {
        return json(fichier, new TypeReference<>() { });
    }

    public static List<Participant> participants(Path fichier) {
        return json(fichier, new TypeReference<>() { });
    }

    private static <T> T json(Path fichier, TypeReference<T> type) {
        try {
            return JSON.readValue(fichier.toFile(), type);
        } catch (ValueInstantiationException refus) {
            throw refus.getCause() instanceof CeremonieRefusee regle ? regle
                    : new CeremonieRefusee("« " + fichier.getFileName() + " » incomplet.");
        } catch (tools.jackson.core.JacksonException illisible) {
            throw new CeremonieRefusee("« " + fichier.getFileName() + " » illisible.");
        }
    }

    public static Map<String, ProfilCertificat> profils(Path fichier) {
        try {
            List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("ceremonie", new FileSystemResource(fichier));
            Map<String, ProfilConfigure> profils = new Binder(ConfigurationPropertySources.from(sources),
                    new PropertySourcesPlaceholdersResolver(sources))
                    .bind(PROFILS, Bindable.mapOf(String.class, ProfilConfigure.class))
                    .orElseThrow(() -> new CeremonieRefusee("« " + fichier.getFileName() + " » ne déclare aucun profil."));
            return ProfilsDeConfiguration.versDomaine(profils);
        } catch (IOException | IllegalStateException illisible) {
            // Le chargeur YAML de Spring enveloppe l'erreur de lecture dans une IllegalStateException.
            throw new CeremonieRefusee("« " + fichier.getFileName() + " » illisible.");
        }
    }

    public static ProcesVerbal procesVerbal(Path fichier) {
        try {
            return ProcesVerbal.depuisTexte(Files.readString(fichier, StandardCharsets.UTF_8));
        } catch (IOException illisible) {
            throw new CeremonieRefusee("« " + fichier.getFileName() + " » illisible.");
        }
    }

    public static X509Certificate certificat(Path fichier) {
        try {
            return ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem.lire(fichier).get(0);
        } catch (IllegalStateException illisible) {
            throw new CeremonieRefusee("« " + fichier.getFileName() + " » : certificat illisible.");
        }
    }
}
