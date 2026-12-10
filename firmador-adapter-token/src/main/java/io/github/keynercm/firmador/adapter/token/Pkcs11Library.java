package io.github.keynercm.firmador.adapter.token;

import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Valida la ruta de la librería PKCS#11 del fabricante de la tarjeta antes de cargarla.
 *
 * <p>Cargar una librería nativa ejecuta su código, así que solo se aceptan rutas absolutas a un
 * archivo existente con extensión de librería. Las rutas relativas se rechazan para evitar cargar
 * una librería plantada en el directorio de trabajo (<i>DLL hijacking</i>).
 */
final class Pkcs11Library {

  private static final Set<String> EXTENSIONS = Set.of(".dll", ".so", ".dylib");

  private Pkcs11Library() {}

  /**
   * Comprueba la ruta y la resuelve a su ubicación real.
   *
   * @param library ruta indicada por el usuario o la configuración
   * @return ruta real, sin enlaces simbólicos
   * @throws SigningException si la ruta no es aceptable
   */
  static Path validate(Path library) {
    if (!library.isAbsolute()) {
      throw new SigningException("La ruta de la librería PKCS#11 debe ser absoluta: " + library);
    }
    String fileName = String.valueOf(library.getFileName()).toLowerCase(Locale.ROOT);
    if (EXTENSIONS.stream().noneMatch(fileName::endsWith)) {
      throw new SigningException(
          "El archivo indicado no es una librería (.dll, .so o .dylib): " + library);
    }
    if (!Files.isRegularFile(library) || !Files.isReadable(library)) {
      throw new SigningException("No se encontró la librería PKCS#11: " + library);
    }
    try {
      return library.toRealPath();
    } catch (IOException e) {
      throw new SigningException("No se pudo acceder a la librería PKCS#11: " + library, e);
    }
  }
}
