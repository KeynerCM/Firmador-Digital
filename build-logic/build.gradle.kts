plugins { `kotlin-dsl` }

dependencies {
  implementation(libs.spotless.gradle)
  implementation(libs.errorprone.gradle)
  implementation(libs.spotbugs.gradle)
}
