plugins {
    `java-library`
    application
}

group = "org.genrelab"
version = "2.0.0-SNAPSHOT"

java {
    toolchain {
        // Pinned to an LTS that is actually installed on normal machines and on CI runners.
        // 1.x pinned Java 25 with no toolchain download repository configured, so the build
        // simply could not run anywhere that did not already have it.
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

dependencies {
    implementation(libs.jackson.databind)
    implementation(libs.jackson.yaml)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

application {
    mainClass = "org.genrelab.model.Cli"
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("failed") }
    // Tests read the shipped example, which lives outside the module. Passed as a property
    // rather than a relative path so the suite does not depend on the working directory.
    systemProperty(
        "genrelab.exampleDir",
        rootProject.layout.projectDirectory.dir("data/example").asFile.absolutePath,
    )
}

/**
 * `./gradlew check` is the single gate: compile, test, and validate the example data.
 * Keeping validation inside `check` means the shipped example can never drift from the rules
 * without CI noticing.
 */
val validateExample by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Validate the example data directory against the metamodel rules."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "org.genrelab.model.Cli"
    args("validate", rootProject.layout.projectDirectory.dir("data/example").asFile.absolutePath)
}

tasks.check {
    dependsOn(validateExample)
}
