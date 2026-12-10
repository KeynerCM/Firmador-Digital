plugins { id("firmador.java-conventions") }

description = "Punto de entrada y raíz de composición: conecta adaptadores con casos de uso."

dependencies {
  implementation(project(":firmador-ui"))
  implementation(project(":firmador-adapter-dss"))
  implementation(project(":firmador-adapter-token"))
  implementation(project(":firmador-adapter-pdfbox"))
  implementation(project(":firmador-adapter-infra"))

  testImplementation(libs.archunit)
}
