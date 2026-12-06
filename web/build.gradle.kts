plugins {
    `java-library`
    application
}

group = "org.genrelab"
version = "2.0.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

dependencies {
    implementation(project(":model"))
    implementation(project(":diagram"))
    implementation(libs.jackson.databind)

    // Logic-less templates, one jar with no transitive dependencies. Logic-less on purpose:
    // anything a template cannot express has to live in a view model, where it is testable.
    implementation(libs.jmustache)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

application {
    mainClass = "org.genrelab.web.Main"
}

// The distribution bundles third-party jars, whose licences require their notices to travel
// with it -- jmustache's BSD licence in particular, for binary redistribution.
distributions {
    main {
        contents {
            from(rootProject.file("LICENSE"), rootProject.file("NOTICE"))
            into("licenses") { from(rootProject.file("licenses")) }
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("failed") }
    systemProperty(
        "genrelab.dataDir",
        rootProject.layout.projectDirectory.dir("data").asFile.absolutePath,
    )
}

/**
 * `./gradlew :web:run` serves data/example on http://127.0.0.1:8080 by default. The defaults
 * are in Settings: arguments set here would override them, and genrelab.yaml as well.
 */
tasks.named<JavaExec>("run") {
    workingDir = rootProject.layout.projectDirectory.asFile
}
