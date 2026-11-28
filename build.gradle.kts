/**
 * Repository-level tooling. No code is built here; the modules are in `model/`, `diagram/`
 * and `web/`.
 */

/**
 * Classpath for the one-shot 1.x importer. A configuration of its own, so Groovy stays a
 * tool dependency and never reaches the shipped modules -- `./gradlew :web:run` must not pull
 * in a language runtime that only a migration needs.
 */
val legacyImport: Configuration by configurations.creating

// Repositories come from settings.gradle.kts; declaring one here is refused on purpose.
dependencies {
    legacyImport(libs.groovy)
}

/**
 * Reads the enums out of a compiled GenreLab 1.x build and writes a domain definition.
 *
 * The 1.x vocabulary lived in Groovy enums, and their *fields* -- labels, colours, parent
 * references, default edges -- are all still there in the compiled classes. So this loads
 * them and reads them, rather than parsing source or asking anyone to fill in a skeleton.
 *
 *   ./gradlew importDomain -Pclasses=/path/to/1x/build/classes/groovy/main \
 *                          -Pout=mydata/biobank.domain.yaml \
 *                          [-Pmessages=/path/to/messages_de.properties] \
 *                          [-PdomainId=BIOBANK] [-PcentralSystem=LIQUID_LIMS]
 */
tasks.register<JavaExec>("importDomain") {
    group = "migration"
    description = "Write a domain definition from the enums of a compiled GenreLab 1.x build."

    val classes = providers.gradleProperty("classes")
    val out = providers.gradleProperty("out")
    val messages = providers.gradleProperty("messages")
    val domainId = providers.gradleProperty("domainId")
    val centralSystem = providers.gradleProperty("centralSystem")

    // The legacy classes go on the classpath beside Groovy; the script finds them by name.
    // Accepts a full classpath, not just one directory: a 1.x build needs its own
    // dependencies present to load (@Slf4j fields pull in slf4j, for instance).
    classpath = legacyImport + files(
        classes.orElse("").map { it.split(java.io.File.pathSeparator).filter(String::isNotBlank) })
    mainClass = "groovy.ui.GroovyMain"
    workingDir = rootProject.layout.projectDirectory.asFile

    doFirst {
        if (!classes.isPresent || !out.isPresent) {
            throw GradleException(
                "importDomain needs -Pclasses=<1.x classpath> and -Pout=<file.yaml>\n" +
                    "  -Pclasses accepts several entries separated by '${java.io.File.pathSeparator}'")
        }
        val arguments = mutableListOf("tools/import-domain.groovy", "--out", out.get())
        if (messages.isPresent) arguments += listOf("--messages", messages.get())
        if (domainId.isPresent) arguments += listOf("--domain-id", domainId.get())
        if (centralSystem.isPresent) arguments += listOf("--central-system", centralSystem.get())
        args = arguments
    }
}

/**
 * Compile the importer without running it.
 *
 * The script is only executed during a migration, so a syntax error in it would otherwise
 * sit undiscovered until the one day someone needs it. This cannot check its behaviour --
 * that needs real 1.x classes, and the verification procedure is in the script's header --
 * but it does catch the failure a later edit is most likely to introduce.
 */
val checkImporterCompiles by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Compile tools/import-domain.groovy to prove it still parses."

    classpath = legacyImport
    mainClass = "org.codehaus.groovy.tools.FileSystemCompiler"
    workingDir = rootProject.layout.projectDirectory.asFile

    val output = layout.buildDirectory.dir("importer-syntax-check")
    outputs.dir(output)
    inputs.file(rootProject.layout.projectDirectory.file("tools/import-domain.groovy"))

    doFirst {
        args = listOf("-d", output.get().asFile.absolutePath, "tools/import-domain.groovy")
    }
}

tasks.register("check") {
    group = "verification"
    dependsOn(checkImporterCompiles)
}

/**
 * Resolve every resolvable configuration in every module.
 *
 * Only useful with `--write-verification-metadata`. Gradle records a checksum for what the
 * build actually reads, and it caches *parsed* module metadata -- so on a warm cache it never
 * re-reads a parent POM and the checksum for that POM is never written. The file then passes
 * here and fails on a cold machine or in CI, which is exactly what happened: four parent POMs
 * and BOMs that this project never names directly, but that Gradle must read to parse the
 * POMs of things it does.
 *
 * So regeneration needs two things: every configuration resolved, and nothing warm.
 *
 *   ./gradlew --write-verification-metadata sha256 resolveAll --refresh-dependencies
 */
tasks.register("resolveAll") {
    group = "verification"
    description = "Resolve every configuration, so dependency verification can see all of it."

    // Reaches across projects deliberately, which the configuration cache forbids. Saying so
    // gives a clear message instead of an obscure failure if the cache is turned on later.
    notCompatibleWithConfigurationCache("resolves every project's configurations on purpose")

    val configurations = allprojects.flatMap { project ->
        project.configurations.filter { it.isCanBeResolved }
    }
    doLast {
        configurations.forEach { configuration ->
            runCatching { configuration.resolve() }
                .onFailure { logger.info("skipped ${configuration.name}: ${it.message}") }
        }
    }
}
