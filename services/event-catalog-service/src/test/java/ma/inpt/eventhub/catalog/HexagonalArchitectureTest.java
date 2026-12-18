package ma.inpt.eventhub.catalog;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "ma.inpt.eventhub.catalog", importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    @ArchTest
    static final ArchRule domainDoesNotDependOnSpring = noClasses().that().resideInAPackage("..catalog.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..")
            .because("the domain model is framework-free");

    @ArchTest
    static final ArchRule domainDoesNotDependOnPersistenceOrWebApis = noClasses().that()
            .resideInAPackage("..catalog.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("jakarta..", "javax..", "org.hibernate..",
                    "com.fasterxml..", "org.slf4j..", "com.rabbitmq..")
            .because("the domain has zero framework dependencies");

    @ArchTest
    static final ArchRule domainDoesNotDependOnOuterLayers = noClasses().that().resideInAPackage("..catalog.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..catalog.infrastructure..", "..catalog.application..");

    @ArchTest
    static final ArchRule applicationDoesNotDependOnInfrastructure = noClasses().that()
            .resideInAPackage("..catalog.application..")
            .should().dependOnClassesThat().resideInAnyPackage("..catalog.infrastructure..");

    @ArchTest
    static final ArchRule applicationIsFrameworkFree = noClasses().that().resideInAPackage("..catalog.application..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..",
                    "com.fasterxml..", "org.springframework.amqp..");
}