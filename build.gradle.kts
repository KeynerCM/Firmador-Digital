plugins { alias(libs.plugins.cyclonedx) }

group = "io.github.keynercm.firmador"

version = "0.4.0"

allprojects {
  group = rootProject.group
  version = rootProject.version
}
