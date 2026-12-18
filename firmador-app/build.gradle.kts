plugins {
  id("firmador.javafx-conventions")
  application
  id("firmador.packaging-conventions")
}

coverage.minimum(lines = 0.6, branches = 0.5)

description = "Punto de entrada y raíz de composición: conecta adaptadores con casos de uso."

dependencies {
  implementation(project(":firmador-ui"))
  implementation(project(":firmador-adapter-dss"))
  implementation(project(":firmador-adapter-token"))
  implementation(project(":firmador-adapter-pdfbox"))
  implementation(project(":firmador-adapter-infra"))
  implementation(libs.picocli)
  runtimeOnly(libs.slf4j.simple)

  testImplementation(libs.archunit)
  testImplementation(testFixtures(project(":firmador-adapter-dss")))
  // Fuzzing con Jazzer (docs/fuzzing.md).
  testImplementation(libs.jazzer.junit)
}

application {
  applicationName = "firmador"
  mainModule = "io.github.keynercm.firmador.app"
  mainClass = "io.github.keynercm.firmador.app.FirmadorCli"
  // DSS se publica como módulos automáticos que no declaran sus dependencias (commons-io,
  // JAXB, etc.), y el cliente HTTP usa jdk.net; se agregan explícitamente al grafo de módulos.
  // JavaFX carga sus librerías nativas y el adaptador de la tarjeta comprueba la firma Authenticode
  // de la librería PKCS#11 con WinVerifyTrust: los dos tienen acceso nativo explícito (JEP 472).
  applicationDefaultJvmArgs =
    listOf(
      "--add-modules",
      "ALL-MODULE-PATH,jdk.net,java.naming",
      "--enable-native-access=javafx.graphics,io.github.keynercm.firmador.adapter.token",
    )
}
