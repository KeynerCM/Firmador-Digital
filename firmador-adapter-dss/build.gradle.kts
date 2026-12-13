plugins {
  id("firmador.java-conventions")
  `java-test-fixtures`
}

description = "Adaptador de firma y validación PAdES basado en EU DSS."

dependencies {
  api(project(":firmador-domain"))
  api(platform(libs.dss.bom))
  // DssTrustServices expone tipos de DSS (certificados, TSA, fuentes de revocación) en su API.
  api(libs.dss.spi)
  api(libs.dss.model)
  implementation(libs.dss.pades.pdfbox)
  implementation(libs.dss.service)
  implementation(libs.dss.validation)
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
}
