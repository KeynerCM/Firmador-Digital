plugins { id("firmador.java-conventions") }

description = "Adaptador de acceso a la tarjeta de firma (MSCAPI y PKCS#11)."

dependencies {
  api(project(":firmador-domain"))
  implementation(platform(libs.dss.bom))
  implementation(libs.dss.token)
  runtimeOnly(libs.dss.utils.apache.commons)
}

// Las pruebas de la firma Authenticode llaman a WinVerifyTrust (FFM, JEP 472).
tasks.test { jvmArgs("--enable-native-access=ALL-UNNAMED") }
