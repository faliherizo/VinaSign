package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/** Scénarios de src/bdd/resources/fonctionnalites, exécutés par Surefire avec les autres tests (mêmes portes). */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("fonctionnalites")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "ca.vinaitsolution.vinasign.servicesconfiance.bdd")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "summary, html:target/bdd/rapport.html, json:target/bdd/rapport.json")
class BddTest {
}
