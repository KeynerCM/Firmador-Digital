plugins {
  id("firmador.java-conventions")
  `java-test-fixtures`
}

coverage.minimum(lines = 0.85, branches = 0.70)

description = "Adaptador de firma y validación PAdES basado en EU DSS."

dependencies {
  api(project(":firmador-domain"))
  api(platform(libs.dss.bom))
  // DssTrustServices expone tipos de DSS (certificados, TSA, fuentes de revocación) en su API.
  api(libs.dss.spi)
  api(libs.dss.model)
  implementation(libs.dss.pades.pdfbox)
  implementation(libs.dss.service)
  // Archivos temporales para las revisiones que DSS escribe al firmar (PdfObjFactories).
  implementation(libs.dss.document)
  implementation(libs.dss.validation)
  // Sellos de tiempo de documento visibles (VisibleDocumentTimestamps); ya llega con DSS.
  implementation(libs.pdfbox)
  runtimeOnly(libs.dss.utils.apache.commons)
  runtimeOnly(libs.dss.crl.parser.stream)
  // Implementación CMS en memoria y política de validación predeterminada (constraint.xml).
  runtimeOnly(libs.dss.cms.`object`)
  runtimeOnly(libs.dss.policy.jaxb)

  // PKI de prueba (CA, TSA y CRL) compartida con las pruebas de otros módulos.
  testFixturesApi(project(":firmador-domain"))
  testFixturesImplementation(platform(libs.dss.bom))
  testFixturesImplementation(libs.dss.spi)
  testFixturesImplementation(libs.dss.model)
  testFixturesImplementation(libs.bouncycastle.pkix)

  // Fuzzing con Jazzer (docs/fuzzing.md).
  testImplementation(libs.jazzer.junit)
  // Corpus de ataques de pdf-insecurity.org: los documentos se arman y manipulan con PDFBox.
  testImplementation(libs.pdfbox)
}

// Jazzer instrumenta DSS, PDFBox y Bouncy Castle para guiar el fuzzing dentro de esas librerías, no solo en el
// adaptador (docs/fuzzing.md). La lista va separada como las rutas del sistema.
tasks.test {
  systemProperty(
    "jazzer.instrumentation_includes",
    listOf("io.github.keynercm.**", "eu.europa.esig.dss.**", "org.apache.pdfbox.**", "org.bouncycastle.**").joinToString(File.pathSeparator),
  )
}

// Carpeta temporal propia de estas pruebas: Gradle corre a la vez las pruebas de otros módulos que también firman
// con DSS, y TemporaryFilesTest vería sus carpetas «firmador-dss-*» en la carpeta temporal compartida del sistema.
// La propiedad se fija al ejecutar para que la ruta absoluta no entre en la clave de la caché de compilación.
tasks.test {
  val testTemporaryFolder = layout.buildDirectory.dir("tmp/pruebas")
  doFirst {
    val folder = testTemporaryFolder.get().asFile
    folder.mkdirs()
    systemProperty("java.io.tmpdir", folder.absolutePath)
  }
}
