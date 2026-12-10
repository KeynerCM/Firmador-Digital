// Umbral de cobertura para los módulos del núcleo (dominio y casos de uso).

plugins { id("firmador.java-conventions") }

val minimumLineCoverage = "0.80".toBigDecimal()

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
  dependsOn(tasks.named("test"))
  violationRules {
    rule {
      limit {
        counter = "LINE"
        minimum = minimumLineCoverage
      }
    }
  }
}

tasks.named("check") { dependsOn(tasks.named("jacocoTestCoverageVerification")) }
