package io.github.keynercm.firmador.app;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Reglas de la arquitectura hexagonal (ver docs/adr/0002-arquitectura-hexagonal.md).
 *
 * <p>Mientras los módulos estén vacíos se permite que una regla no aplique a ninguna clase; al
 * crecer el código las reglas se vuelven efectivas sin cambiar este archivo.
 */
class ArchitectureTest {

  private static final String BASE = "io.github.keynercm.firmador";
  private static final String DOMAIN = BASE + ".domain..";
  private static final String APPLICATION = BASE + ".application..";
  private static final String ADAPTERS = BASE + ".adapter..";
  private static final String UI = BASE + ".ui..";
  private static final String APP = BASE + ".app..";

  private static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE);
  }

  @Test
  void domainDependsOnlyOnTheJdk() {
    noClasses()
        .that()
        .resideInAPackage(DOMAIN)
        .should()
        .dependOnClassesThat()
        .resideOutsideOfPackages(DOMAIN, "java..")
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void applicationDoesNotKnowAdaptersOrUi() {
    noClasses()
        .that()
        .resideInAPackage(APPLICATION)
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(ADAPTERS, UI, APP)
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void adaptersDependOnlyOnTheDomain() {
    noClasses()
        .that()
        .resideInAPackage(ADAPTERS)
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(APPLICATION, UI, APP)
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void adaptersAreIndependentOfEachOther() {
    slices()
        .matching(BASE + ".adapter.(*)..")
        .should()
        .notDependOnEachOther()
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void uiDoesNotUseSigningOrPdfLibrariesDirectly() {
    noClasses()
        .that()
        .resideInAPackage(UI)
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(ADAPTERS, "eu.europa.esig..", "org.apache.pdfbox..")
        .allowEmptyShould(true)
        .check(classes);
  }

  @Test
  void modulesAreFreeOfCycles() {
    slices()
        .matching(BASE + ".(*)..")
        .should()
        .beFreeOfCycles()
        .allowEmptyShould(true)
        .check(classes);
  }
}
