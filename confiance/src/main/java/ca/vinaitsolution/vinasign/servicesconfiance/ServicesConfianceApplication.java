package ca.vinaitsolution.vinasign.servicesconfiance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Services de confiance opérés par Vina (VS-ADR-010) : déployable distinct de la plateforme. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ServicesConfianceApplication {

    public static void main(String[] arguments) {
        SpringApplication.run(ServicesConfianceApplication.class, arguments);
    }
}
