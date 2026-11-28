rootProject.name = "genrelab"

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
