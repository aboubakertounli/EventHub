package ma.inpt.eventhub.payment;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

class HexagonalArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("ma.inpt.eventhub.payment");

    @Test
    void domainIsFrameworkFreeAndIndependent() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..",
                        "org.springframework..", "com.fasterxml..", "io.github.resilience4j..", "jakarta..")
                .check(CLASSES);
    }

    @Test
    void applicationDoesNotDependOnInfrastructureOrSpring() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "org.springframework..",
                        "io.github.resilience4j..", "com.fasterxml..")
                .check(CLASSES);
    }
}