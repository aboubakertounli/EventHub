package ma.inpt.eventhub.booking.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Enforces hexagonal boundaries: the domain must be pure, depending on nothing from the
 * application or infrastructure layers nor any framework.
 */
@AnalyzeClasses(
        packages = "ma.inpt.eventhub.booking",
        importOptions = {ImportOption.DoNotIncludeTests.class})
class ArchitectureTest {

    @ArchTest
    static final ArchRule domain_does_not_depend_on_application_or_infrastructure =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "..application..",
                            "..infrastructure..");

    @ArchTest
    static final ArchRule domain_is_framework_free =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "jakarta..",
                            "javax.persistence..",
                            "io.micrometer..",
                            "org.flywaydb..",
                            "io.minio..",
                            "com.rabbitmq..",
                            "org.springframework.amqp..",
                            "com.fasterxml.jackson..");

    @ArchTest
    static final ArchRule application_does_not_depend_on_infrastructure =
            noClasses()
                    .that().resideInAPackage("..application..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..infrastructure..");
}
