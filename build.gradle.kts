plugins { alias(libs.plugins.cyclonedx) }

group = "io.github.keynercm.firmador"

version = "0.3.0-SNAPSHOT"

allprojects {
  group = rootProject.group
  version = rootProject.version
}
