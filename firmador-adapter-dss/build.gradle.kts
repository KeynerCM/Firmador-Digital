plugins { id("firmador.java-conventions") }

description = "Adaptador de firma y validación PAdES basado en EU DSS."

dependencies {
  api(project(":firmador-domain"))
  implementation(platform(libs.dss.bom))
  implementation(libs.dss.pades.pdfbox)
  implementation(libs.dss.service)
  implementation(libs.dss.validation)
  runtimeOnly(libs.dss.utils.apache.commons)
  runtimeOnly(libs.dss.crl.parser.stream)
  // Implementación CMS en memoria y política de validación predeterminada (constraint.xml).
  runtimeOnly(libs.dss.cms.`object`)
  runtimeOnly(libs.dss.policy.jaxb)
}
