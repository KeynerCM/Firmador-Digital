plugins { alias(libs.plugins.cyclonedx) }

group = "io.github.keynercm.firmador"

version = "0.6.0-SNAPSHOT"

allprojects {
  group = rootProject.group
  version = rootProject.version
}
