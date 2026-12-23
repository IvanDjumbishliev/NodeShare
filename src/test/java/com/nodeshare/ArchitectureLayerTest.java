package com.nodeshare;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import org.springframework.web.bind.annotation.RestController;

/**
 * Enforces one-way layered dependencies across presentation, application, domain, and infrastructure.
 */
@AnalyzeClasses(
        packages = "com.nodeshare",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class ArchitectureLayerTest {

    @ArchTest
    static final ArchRule top_level_layers_are_free_of_cycles =
            SlicesRuleDefinition.slices()
                    .matching("com.nodeshare.(*)..")
                    .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule presentation_does_not_access_infrastructure_repositories_or_sql =
            noClasses()
                    .that().resideInAPackage("com.nodeshare.presentation..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.nodeshare.infrastructure..",
                            "com.nodeshare.domain.repository..",
                            "jakarta.persistence..",
                            "org.hibernate..",
                            "java.sql..",
                            "org.springframework.jdbc..",
                            "org.springframework.data.."
                    );

    @ArchTest
    static final ArchRule application_does_not_depend_on_presentation_infrastructure_or_jpa =
            noClasses()
                    .that().resideInAPackage("com.nodeshare.application..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.nodeshare.presentation..",
                            "com.nodeshare.infrastructure..",
                            "jakarta.persistence..",
                            "org.hibernate..",
                            "java.sql..",
                            "jakarta.servlet.."
                    );

    @ArchTest
    static final ArchRule infrastructure_does_not_depend_on_presentation =
            noClasses()
                    .that().resideInAPackage("com.nodeshare.infrastructure..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.nodeshare.presentation..");

    @ArchTest
    static final ArchRule rest_controllers_reside_only_in_presentation_package =
            classes()
                    .that().areAnnotatedWith(RestController.class)
                    .should().resideInAPackage("com.nodeshare.presentation..");
}
