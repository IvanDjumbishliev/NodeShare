package com.nodeshare.domain;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

@AnalyzeClasses(packages = "com.nodeshare", importOptions = ImportOption.DoNotIncludeTests.class)
public final class DomainPurityArchTest {

    @ArchTest
    public static final ArchRule domain_depends_only_on_java_and_domain =
            noClasses()
                    .that()
                    .resideInAPackage("com.nodeshare.domain..")
                    .should()
                    .dependOnClassesThat()
                    .resideOutsideOfPackages("java..", "com.nodeshare.domain..");

    @ArchTest
    public static final ArchRule domain_has_no_framework_or_persistence_dependencies =
            noClasses()
                    .that()
                    .resideInAPackage("com.nodeshare.domain..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "jakarta..",
                            "javax..",
                            "org.hibernate..");

    @ArchTest
    public static final ArchRule exception_package_depends_only_on_java_and_self =
            noClasses()
                    .that()
                    .resideInAPackage("com.nodeshare.domain.exception..")
                    .should()
                    .dependOnClassesThat()
                    .resideOutsideOfPackages(
                            "java..",
                            "com.nodeshare.domain.exception..");

    @ArchTest
    public static final ArchRule model_package_depends_only_on_java_self_and_exception =
            noClasses()
                    .that()
                    .resideInAPackage("com.nodeshare.domain.model..")
                    .should()
                    .dependOnClassesThat()
                    .resideOutsideOfPackages(
                            "java..",
                            "com.nodeshare.domain.model..",
                            "com.nodeshare.domain.exception..");

    @ArchTest
    public static final ArchRule event_package_depends_only_on_java_self_model_and_exception =
            noClasses()
                    .that()
                    .resideInAPackage("com.nodeshare.domain.event..")
                    .should()
                    .dependOnClassesThat()
                    .resideOutsideOfPackages(
                            "java..",
                            "com.nodeshare.domain.event..",
                            "com.nodeshare.domain.model..",
                            "com.nodeshare.domain.exception..");

    @ArchTest
    public static final ArchRule repository_package_depends_only_on_java_self_and_model =
            noClasses()
                    .that()
                    .resideInAPackage("com.nodeshare.domain.repository..")
                    .should()
                    .dependOnClassesThat()
                    .resideOutsideOfPackages(
                            "java..",
                            "com.nodeshare.domain.repository..",
                            "com.nodeshare.domain.model..");

    @ArchTest
    public static final ArchRule allocation_package_depends_only_on_java_self_model_and_exception =
            noClasses()
                    .that()
                    .resideInAPackage("com.nodeshare.domain.allocation..")
                    .should()
                    .dependOnClassesThat()
                    .resideOutsideOfPackages(
                            "java..",
                            "com.nodeshare.domain.allocation..",
                            "com.nodeshare.domain.model..",
                            "com.nodeshare.domain.exception..")
                    .allowEmptyShould(true);

    @ArchTest
    public static final ArchRule domain_subpackages_are_free_of_cycles =
            slices()
                    .matching("com.nodeshare.domain.(*)..")
                    .should()
                    .beFreeOfCycles();

    @ArchTest
    public static final ArchRule domain_repositories_are_pure_interfaces =
            classes()
                    .that()
                    .resideInAPackage("com.nodeshare.domain.repository..")
                    .should()
                    .beInterfaces();
}
