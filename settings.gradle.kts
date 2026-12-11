pluginManagement {
  includeBuild("build-logic")
  repositories {
    // Espejo de Maven Central (Google): reduce los "429 Too Many Requests" en CI. La integridad
    // no depende del repositorio: gradle/verification-metadata.xml fija el SHA-256 de cada artefacto.
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    gradlePluginPortal()
    mavenCentral()
  }
}

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories {
    // Espejo de Maven Central (Google): reduce los "429 Too Many Requests" en CI. La integridad
    // no depende del repositorio: gradle/verification-metadata.xml fija el SHA-256 de cada artefacto.
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
  }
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
