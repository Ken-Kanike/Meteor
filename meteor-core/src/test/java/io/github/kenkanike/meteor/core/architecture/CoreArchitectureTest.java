package io.github.kenkanike.meteor.core.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Keeps the core library small and free of framework code, so the api and the runner share plain rules.
 */
@AnalyzeClasses(packages = "io.github.kenkanike.meteor.core", importOptions = ImportOption.DoNotIncludeTests.class)
class CoreArchitectureTest {

    @ArchTest
    static final ArchRule coreDoesNotUseSpring = noClasses()
            .should().dependOnClassesThat().resideInAPackage("org.springframework..")
            .because("meteor-core is shared by the api and the runner and must stay framework-free");

    @ArchTest
    static final ArchRule coreDoesNotDependOnTheApiOrRunner = noClasses()
            .should().dependOnClassesThat().resideInAnyPackage(
                    "io.github.kenkanike.meteor.api..", "io.github.kenkanike.meteor.runner..")
            .because("dependencies point inwards, towards the core");

    @ArchTest
    static final ArchRule planModelDoesNotKnowAboutJmeter = noClasses()
            .that().resideInAPackage("..core.plan..")
            .should().dependOnClassesThat().resideInAPackage("org.apache.jmeter..")
            .because("the plan format must not change when JMeter does");

    @ArchTest
    static final ArchRule safetyRulesDoNotKnowAboutJmeter = noClasses()
            .that().resideInAPackage("..core.safety..")
            .should().dependOnClassesThat().resideInAPackage("org.apache.jmeter..")
            .because("safety rules are checked by the api, which never runs JMeter");
}
