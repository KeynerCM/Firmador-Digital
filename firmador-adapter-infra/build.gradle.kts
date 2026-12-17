plugins { id("firmador.java-conventions") }

coverage.minimum(lines = 0.9, branches = 0.85)

description = "Adaptador de configuración, historial local y anclas de confianza."

dependencies {
  api(project(":firmador-domain"))
  implementation(libs.jackson.databind)
  // Fuzzing con Jazzer (docs/fuzzing.md).
  testImplementation(libs.jazzer.junit)
}

// Jazzer instrumenta Jackson para guiar el fuzzing dentro de esas librerías, no solo en el
// adaptador (docs/fuzzing.md). La lista va separada como las rutas del sistema.
tasks.test {
  systemProperty(
    "jazzer.instrumentation_includes",
    listOf("io.github.keynercm.**", "tools.jackson.**").joinToString(File.pathSeparator),
  )
}
