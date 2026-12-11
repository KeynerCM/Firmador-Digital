import java.io.File
import org.gradle.api.GradleException

/** Utilidades de archivos para las tareas de empaquetado. */
object PackagingFiles {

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
