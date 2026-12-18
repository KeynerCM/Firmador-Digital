plugins { id("firmador.java-conventions") }

coverage.minimum(lines = 0.9, branches = 0.8)

description = "Adaptador de lectura, render y sello visual de PDF basado en Apache PDFBox."

dependencies {
  api(project(":firmador-domain"))
  implementation(libs.pdfbox)
  // Fuzzing con Jazzer (docs/fuzzing.md).
  testImplementation(libs.jazzer.junit)
}

// Jazzer instrumenta PDFBox y FontBox para guiar el fuzzing dentro de esas librerías, no solo en el
// adaptador (docs/fuzzing.md). La lista va separada como las rutas del sistema.
tasks.test {
  systemProperty(
    "jazzer.instrumentation_includes",
    listOf("io.github.keynercm.**", "org.apache.pdfbox.**", "org.apache.fontbox.**").joinToString(File.pathSeparator),
  )
}
