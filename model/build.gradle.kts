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
    // `api`, not `implementation`: the public model types carry Jackson annotations and
    // DataDirectory hands out configured ObjectMappers, so Jackson is part of this module's
    // surface. Declaring it as implementation made consumers compile with the annotations
    // missing, which -Xlint flags.
    api(libs.jackson.databind)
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
        "genrelab.dataDir",
        rootProject.layout.projectDirectory.dir("data").asFile.absolutePath,
    )
}

/**
 * Relative paths in `--args` should mean what the person typing them means: relative to the
 * repository, not to this module's directory.
 */
tasks.named<JavaExec>("run") {
    workingDir = rootProject.layout.projectDirectory.asFile
}

/**
 * `./gradlew check` is the single gate: compile, test, and validate every shipped data
 * directory. Keeping validation inside `check` means a fixture can never drift from the rules
 * without CI noticing.
 */
val validateData by tasks.registering {
    group = "verification"
    description = "Validate every data directory under data/."
}

rootProject.layout.projectDirectory.dir("data").asFile
    .listFiles { file: java.io.File -> file.isDirectory }
    .orEmpty()
    .sortedBy { it.name }
    .forEach { dir ->
        val task = tasks.register<JavaExec>("validate${dir.name.replaceFirstChar { it.uppercase() }}") {
            group = "verification"
            description = "Validate data/${dir.name} against the metamodel rules."
            classpath = sourceSets["main"].runtimeClasspath
            mainClass = "org.genrelab.model.Cli"
            args("validate", dir.absolutePath)
        }
        validateData.configure { dependsOn(task) }
    }

tasks.check {
    dependsOn(validateData)
}
