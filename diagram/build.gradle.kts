plugins {
    `java-library`
}

group = "org.genrelab"
version = "2.0.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

dependencies {
    api(project(":model"))

    // PlantUML stays, as the owner asked: its text syntax handles dense data well, and the
    // WBS layout in particular copes with far more attributes than a hand-rolled renderer
    // would. It is `implementation`, not `api`: callers get SVG, never a PlantUML type.
    implementation(libs.plantuml)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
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
