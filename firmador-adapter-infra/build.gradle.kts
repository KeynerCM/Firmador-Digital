plugins { id("firmador.java-conventions") }

description = "Adaptador de configuración, historial local y anclas de confianza."

dependencies {
  api(project(":firmador-domain"))
  implementation(libs.jackson.databind)
  // Fuzzing con Jazzer (docs/fuzzing.md).
  testImplementation(libs.jazzer.junit)
}
