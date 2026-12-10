// JavaFX 25 (LTS) para los módulos de interfaz.
//
// JavaFX publica un JAR nativo por plataforma (clasificador). Se compila contra el del sistema
// actual, y la configuración "javafxAllPlatforms" resuelve los de todas las plataformas solo para
// que gradle/verification-metadata.xml tenga las sumas SHA-256 de cada una y la CI funcione en
// Windows, Linux y macOS.

plugins { id("firmador.java-conventions") }

val libs = the<VersionCatalogsExtension>().named("libs")
val javafxVersion = libs.findVersion("javafx").get().requiredVersion
val javafxModules = listOf("javafx-base", "javafx-graphics", "javafx-controls")
val supportedPlatforms = listOf("win", "linux", "linux-aarch64", "mac", "mac-aarch64")

val currentPlatform: String =
  run {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch").lowercase().let { it == "aarch64" || it == "arm64" }
    when {
      os.contains("win") -> "win"
      os.contains("mac") -> if (arm) "mac-aarch64" else "mac"
      else -> if (arm) "linux-aarch64" else "linux"
    }
  }

dependencies {
  javafxModules.forEach { module ->
    add("implementation", "org.openjfx:$module:$javafxVersion:$currentPlatform")
  }
}

// JavaFX carga librerías nativas; las pruebas corren en el classpath (módulo sin nombre).
tasks.withType<Test>().configureEach { jvmArgs("--enable-native-access=ALL-UNNAMED") }

val javafxAllPlatforms by
  configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    description = "JAR de JavaFX de todas las plataformas, solo para la verificación de dependencias."
  }

dependencies {
  supportedPlatforms.forEach { platform ->
    javafxModules.forEach { module ->
      add(javafxAllPlatforms.name, "org.openjfx:$module:$javafxVersion:$platform")
    }
  }
}

// Descarga los JAR de todas las plataformas; se ejecuta al regenerar
// gradle/verification-metadata.xml (ver CONTRIBUTING.md).
tasks.register("resolveJavafxAllPlatforms") {
  description = "Resuelve JavaFX para todas las plataformas (solo para la verificación)."
  val allPlatforms: FileCollection = javafxAllPlatforms
  inputs.files(allPlatforms)
  doLast { logger.lifecycle("JavaFX resuelto para ${allPlatforms.files.size} archivos") }
}
