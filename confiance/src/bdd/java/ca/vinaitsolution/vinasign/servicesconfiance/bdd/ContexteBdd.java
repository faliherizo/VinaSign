package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import io.cucumber.spring.CucumberContextConfiguration;

/** Les scénarios tournent contre le service complet : même contexte Spring que les tests d'intégration (mis en cache). */
@CucumberContextConfiguration
public class ContexteBdd extends ServiceEssai {
}
