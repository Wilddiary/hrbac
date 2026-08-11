package com.wilddiary.hrbac;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;

class HrbacCoreArchitectureTest {

  private static final JavaClasses CLASSES =
      new ClassFileImporter().importPackages("com.wilddiary.hrbac");

  @Test
  void coreMustNotDependOnSpring() {
    noClasses()
        .that()
        .resideInAPackage("com.wilddiary.hrbac..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("org.springframework..")
        .because("hrbac-core must remain framework-neutral")
        .check(CLASSES);
  }

  @Test
  void coreMustNotDependOnJpa() {
    noClasses()
        .that()
        .resideInAPackage("com.wilddiary.hrbac..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("jakarta.persistence..", "javax.persistence..")
        .because("hrbac-core must not know about JPA")
        .check(CLASSES);
  }

  @Test
  void coreMustNotDependOnNexus() {
    noClasses()
        .that()
        .resideInAPackage("com.wilddiary.hrbac..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("com.databahn..")
        .because("hrbac-core is a generic library and must not reference Nexus")
        .check(CLASSES);
  }

  @Test
  void coreMustNotDependOnServletOrHttp() {
    noClasses()
        .that()
        .resideInAPackage("com.wilddiary.hrbac..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("jakarta.servlet..", "javax.servlet..")
        .because("hrbac-core must not depend on a web container")
        .check(CLASSES);
  }

  @Test
  void publicInterfacesShouldResideInRootPackageOrSubpackages() {
    classes()
        .that()
        .areInterfaces()
        .and()
        .resideInAPackage("com.wilddiary.hrbac")
        .should()
        .resideInAnyPackage("com.wilddiary.hrbac", "com.wilddiary.hrbac..")
        .check(CLASSES);
  }
}
