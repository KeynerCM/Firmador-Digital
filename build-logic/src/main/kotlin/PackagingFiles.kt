import java.io.File
import org.gradle.api.GradleException

/** Utilidades de archivos y versiones para las tareas de empaquetado. */
object PackagingFiles {

  /**
   * Versión que se graba en el instalador y versión que se muestra en el nombre del archivo.
   *
   * @property internal versión numérica para jpackage (Windows la compara para actualizar)
   * @property display versión del nombre del archivo
   */
  data class Versions(val internal: String, val display: String) : java.io.Serializable

  /**
   * Calcula las versiones del instalador.
   *
   * Windows solo actualiza un programa instalado si la versión nueva es mayor, y solo compara los
   * tres primeros números. Para que cada compilación de prueba de `X.Y.0-SNAPSHOT` se pueda
   * instalar sobre la anterior, sin pasar al próximo release, se numera como `X.(Y-1).(1000 + n)`:
   * mayor que el release anterior y que las pruebas previas, y menor que `X.Y.0`. El archivo se
   * llama igual con `X.Y.0-prueba.n`, para que se entienda qué es.
   *
   * macOS no admite versiones que empiecen en 0: ahí se usa 1.0.0 internamente mientras la
   * aplicación sea 0.x.
   *
   * @param projectVersion versión del proyecto, por ejemplo `0.5.0-SNAPSHOT`
   * @param build número de compilación de la CI; vacío fuera de ella
   * @param mac si se empaqueta para macOS
   */
  fun versions(projectVersion: String, build: String, mac: Boolean): Versions {
    val release = projectVersion.substringBefore("-")
    val parts = release.split(".").map { it.toIntOrNull() ?: 0 }
    val (major, minor, patch) = List(3) { parts.getOrElse(it) { 0 } }
    val testBuild = projectVersion.endsWith("-SNAPSHOT") && build.isNotBlank() && patch == 0
    if (testBuild && (build.toIntOrNull() ?: 0) <= 0) {
      throw GradleException(
        "FIRMADOR_INSTALLER_BUILD debe ser un número de compilación positivo: '$build'"
      )
    }
    val numeric =
      when {
        !testBuild -> release
        minor > 0 -> "$major.${minor - 1}.${1000 + build.toInt() % 60000}"
        major > 0 -> "${major - 1}.255.${1000 + build.toInt() % 60000}"
        else -> release
      }
    val display = if (testBuild) "$release-prueba.$build" else release
    val internal = if (mac && numeric.startsWith("0.")) "1.0.0" else numeric
    return Versions(internal, display)
  }

  /**
   * Borra una carpeta de salida. jpackage deja los ejecutables como solo lectura, que en Windows no
   * se pueden borrar sin quitar ese atributo; además, el antivirus puede retenerlos un momento, así
   * que se reintenta antes de fallar con un mensaje claro.
   */
  fun deleteOutput(directory: File) {
    repeat(10) {
      directory.walkBottomUp().forEach { it.setWritable(true) }
      if (!directory.exists() || directory.deleteRecursively()) {
        return
      }
      Thread.sleep(1000)
    }
    throw GradleException(
      "No se pudo borrar $directory; cierre Firmador si está abierto desde esa carpeta."
    )
  }
}
