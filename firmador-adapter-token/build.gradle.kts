plugins { id("firmador.java-conventions") }

coverage.minimum(lines = 0.55, branches = 0.45)

description = "Adaptador de acceso a la tarjeta de firma (MSCAPI y PKCS#11)."

dependencies {
  api(project(":firmador-domain"))
  implementation(platform(libs.dss.bom))
  implementation(libs.dss.token)
  runtimeOnly(libs.dss.utils.apache.commons)
}
