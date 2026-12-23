// El plugin de CycloneDX (SBOM) trae Guava 33.7.1, afectada por GHSA-xxph-c9ww-hj94. En el
// classpath de la compilación se sube a una versión corregida, la misma que usa Error Prone.
buildscript {
  // Los plugins del proyecto raíz también quedan fijados en buildscript-gradle.lockfile.
  configurations.classpath { resolutionStrategy.activateDependencyLocking() }
  dependencies {
    constraints {
      classpath("com.google.guava:guava:33.8.0-jre") { because("GHSA-xxph-c9ww-hj94") }
    }
  }
}

plugins { alias(libs.plugins.cyclonedx) }

group = "io.github.keynercm.firmador"

version = "1.0.0-SNAPSHOT"

allprojects {
  group = rootProject.group
  version = rootProject.version
}
