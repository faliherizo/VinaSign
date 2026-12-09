package ca.vinaitsolution.vinasign.servicesconfiance;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Règles de dépendance du service de confiance (clean architecture, VS-ADR-010) : domaine pur, application sans
 * infrastructure, et aucune dépendance vers la plateforme VinaSign, qui l'appelle mais ne doit jamais être appelée.
 */
class ArchitectureTest {

    private static final String RACINE = "ca.vinaitsolution.vinasign.servicesconfiance";
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages(RACINE);

    @Test
    void le_domaine_ne_depend_que_de_java_et_de_lui_meme() {
        classes().that().resideInAPackage(RACINE + "..domain..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", RACINE + "..domain..")
                .allowEmptyShould(true).check(CLASSES);
    }

    @Test
    void l_application_ne_depend_pas_de_l_infrastructure() {
        noClasses().that().resideInAPackage(RACINE + "..application..")
                .should().dependOnClassesThat().resideInAPackage(RACINE + "..infrastructure..")
                .allowEmptyShould(true).check(CLASSES);
    }

    @Test
    void aucune_dependance_vers_la_plateforme() {
        noClasses().should().dependOnClassesThat(
                        com.tngtech.archunit.base.DescribedPredicate.describe("une classe de la plateforme VinaSign",
                                c -> c.getPackageName().startsWith("ca.vinaitsolution.vinasign.")
                                        && !c.getPackageName().startsWith(RACINE)))
                .check(CLASSES);
    }

    @Test
    void la_cryptographie_passe_par_bouncy_castle_ou_le_jdk_jamais_par_une_implementation_maison() {
        noClasses().should().dependOnClassesThat().haveSimpleNameContaining("Ecdsa")
                .orShould().dependOnClassesThat().haveSimpleNameContaining("Sha256Maison")
                .check(CLASSES);
    }
}
