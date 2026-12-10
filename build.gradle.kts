plugins { alias(libs.plugins.cyclonedx) }

group = "io.github.keynercm.firmador"

version = "0.1.0-SNAPSHOT"

allprojects {
  group = rootProject.group
  version = rootProject.version
}
