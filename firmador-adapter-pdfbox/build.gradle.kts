plugins { id("firmador.java-conventions") }

description = "Adaptador de lectura, render y sello visual de PDF basado en Apache PDFBox."

dependencies {
  api(project(":firmador-domain"))
  implementation(libs.pdfbox)
  // Fuzzing con Jazzer (docs/fuzzing.md).
  testImplementation(libs.jazzer.junit)
}
