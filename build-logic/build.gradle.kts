plugins { `kotlin-dsl` }

// Los plugins que usan las convenciones (Spotless, Error Prone, SpotBugs y sus dependencias)
// quedan fijados en build-logic/gradle.lockfile, igual que las dependencias de los módulos.
dependencyLocking { lockAllConfigurations() }

dependencies {
  implementation(libs.spotless.gradle)
  implementation(libs.errorprone.gradle)
  implementation(libs.spotbugs.gradle)
}
