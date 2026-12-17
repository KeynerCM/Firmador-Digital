// Convenciones comunes para todos los módulos Java del proyecto.
// Cualquier regla de calidad o seguridad que aplique a todo el código vive aquí.

import com.github.spotbugs.snom.Confidence
import com.github.spotbugs.snom.Effort
import com.github.spotbugs.snom.SpotBugsTask
import net.ltgt.gradle.errorprone.errorprone

plugins {
  `java-library`
  jacoco
  id("com.diffplug.spotless")
  id("net.ltgt.errorprone")
  id("com.github.spotbugs")
}

val libs = the<VersionCatalogsExtension>().named("libs")

fun version(alias: String): String = libs.findVersion(alias).get().requiredVersion

fun lib(alias: String) = libs.findLibrary(alias).get()

java { toolchain { languageVersion = JavaLanguageVersion.of(version("java")) } }

// Versiones exactas fijadas en gradle.lockfile de cada módulo.
dependencyLocking { lockAllConfigurations() }

dependencies {
  errorprone(lib("errorprone-core"))
  spotbugsPlugins(lib("findsecbugs-plugin"))

  testImplementation(platform(lib("junit-bom")))
  testImplementation(lib("junit-jupiter"))
  testImplementation(lib("assertj-core"))
  testRuntimeOnly(lib("junit-platform-launcher"))
}

// La versión del proyecto se graba en el descriptor de cada módulo (module-info.class).
val moduleVersion = project.version.toString()

tasks.withType<JavaCompile>().configureEach {
  options.javaModuleVersion = moduleVersion
  options.encoding = "UTF-8"
  options.release = version("java").toInt()
  // EU DSS y otras librerías se publican como módulos automáticos (Automatic-Module-Name);
  // requerirlos es inevitable, así que solo se silencia esa advertencia concreta.
  options.compilerArgs.addAll(
    listOf("-Xlint:all,-requires-automatic,-requires-transitive-automatic", "-Werror", "-parameters")
  )
  options.errorprone {
    disableWarningsInGeneratedCode = true
    // Las advertencias de Error Prone rompen el build igual que las de javac.
    allErrorsAsWarnings = false
    allDisabledChecksAsWarnings = false
  }
}

tasks.withType<Javadoc>().configureEach {
  (options as StandardJavadocDocletOptions).apply {
    encoding = "UTF-8"
    addBooleanOption("Xdoclint:all,-missing", true)
    // Una advertencia de la documentación (enlace roto, HTML mal formado) es un error, como en javac.
    addBooleanOption("Werror", true)
  }
}

// La documentación se genera en cada «check»: así se nota enseguida si deja de compilar.
tasks.named("check") { dependsOn(tasks.named("javadoc")) }

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
  // Las pruebas corren en el classpath (módulo sin nombre) y usan código nativo: JavaFX, el motor
  // de Jazzer y WinVerifyTrust para la firma Authenticode (JEP 472).
  jvmArgs("--enable-native-access=ALL-UNNAMED")
  // 1 GiB: el fuzzing de PDF dibuja páginas y carga estructuras grandes. Sigue por debajo de lo que
  // la aplicación recibe en un equipo normal (un cuarto de la RAM), así que un agotamiento de memoria
  // que el fuzzing encuentre sigue siendo un hallazgo real.
  maxHeapSize = "1g"
  // En CI no hay acceso al informe HTML: los fallos se imprimen con su excepción completa.
  testLogging {
    events("failed", "skipped")
    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    showCauses = true
    showStackTraces = true
  }
  finalizedBy(tasks.named("jacocoTestReport"))
}

jacoco { toolVersion = version("jacoco") }

tasks.named<JacocoReport>("jacocoTestReport") {
  reports {
    xml.required = true
    html.required = true
  }
}

spotless {
  java {
    googleJavaFormat(version("googleJavaFormat"))
    removeUnusedImports()
    trimTrailingWhitespace()
    endWithNewline()
  }
  kotlinGradle {
    target("*.gradle.kts")
    trimTrailingWhitespace()
    endWithNewline()
  }
}

spotbugs {
  toolVersion = version("spotbugs")
  effort = Effort.MAX
  reportLevel = Confidence.LOW
  ignoreFailures = false
}

tasks.withType<SpotBugsTask>().configureEach {
  reports.create("html") { required = true }
  reports.create("sarif") { required = true }
  // Con el archivo auxiliar, SpotBugs no encontraba las clases del dominio al analizar los casos de
  // uso; pasar la ruta auxiliar como argumento garantiza un análisis completo.
  useAuxclasspathFile = false
  // SpotBugs falla si no hay clases que analizar (módulos que aún solo tienen module-info).
  val analyzableClasses =
    classDirs.asFileTree.matching {
      include("**/*.class")
      exclude("**/module-info.class", "**/package-info.class")
    }
  onlyIf("hay clases que analizar") { !analyzableClasses.isEmpty }
}

// Exclusiones justificadas y acotadas: config/spotbugs/main-exclude.xml (producción) y
// config/spotbugs/test-exclude.xml (pruebas).
tasks.withType<SpotBugsTask>().configureEach {
  val filter = if (name == "spotbugsMain") "main-exclude.xml" else "test-exclude.xml"
  excludeFilter = rootProject.layout.projectDirectory.file("config/spotbugs/$filter")
}

// Cobertura mínima de líneas y ramas en todos los módulos; cada uno fija la suya con
// coverage.minimum(...). Se lee después de evaluar el módulo, cuando ya la fijó.
val coverage = extensions.create<CoverageThresholds>("coverage")

coverage.minimum(lines = 0.80, branches = 0.70)

afterEvaluate {
  tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    dependsOn(tasks.named("test"))
    violationRules {
      rule {
        limit {
          counter = "LINE"
          minimum = coverage.lines.get()
        }
        limit {
          counter = "BRANCH"
          minimum = coverage.branches.get()
        }
      }
    }
  }
}

tasks.named("check") { dependsOn(tasks.named("jacocoTestCoverageVerification")) }
