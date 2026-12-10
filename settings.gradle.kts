pluginManagement {
  includeBuild("build-logic")
  repositories {
    gradlePluginPortal()
    mavenCentral()
  }
}

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories { mavenCentral() }
}

rootProject.name = "firmador-digital"

include(
  "firmador-domain",
  "firmador-application",
  "firmador-adapter-dss",
  "firmador-adapter-token",
  "firmador-adapter-pdfbox",
  "firmador-adapter-infra",
  "firmador-ui",
  "firmador-app",
)
