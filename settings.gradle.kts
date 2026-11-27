rootProject.name = "genrelab"

// `legacy-app/` (GenreLab 1.x, Groovy/Jetty) is deliberately NOT a module. It is kept as a
// behavioural reference for the diagram generators and nothing more; including it would put
// a build that cannot run back into the critical path. See CLAUDE.md.
include("model")
include("diagram")
include("web")

dependencyResolutionManagement {
    // Declared once, here, rather than per module: a module cannot quietly add a repository
    // of its own, so every artifact in the build comes from somewhere this file names.
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}
