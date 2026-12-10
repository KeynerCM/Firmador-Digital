dependencyResolutionManagement {
  repositories {
    // Espejo de Maven Central (Google): reduce los "429 Too Many Requests" en CI. La integridad
    // no depende del repositorio: gradle/verification-metadata.xml fija el SHA-256 de cada artefacto.
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    gradlePluginPortal()
    mavenCentral()
  }
  versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}

rootProject.name = "build-logic"
