package io.github.keynercm.firmador.adapter.token;

import static io.github.keynercm.firmador.adapter.token.Texts.tr;

import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Valida la ruta de la librería PKCS#11 del fabricante de la tarjeta antes de cargarla.
 *
 * <p>Cargar una librería nativa ejecuta su código, así que solo se aceptan rutas absolutas a un
 * archivo existente con extensión de librería. Las rutas relativas se rechazan para evitar cargar
 * una librería plantada en el directorio de trabajo (<i>DLL hijacking</i>). En Windows, además,
 * debe tener una firma Authenticode válida ({@link LibrarySignature}).
 */
final class Pkcs11Library {

  /** {@code .dll}, {@code .dylib}, {@code .so} y {@code .so} con versión ({@code .so.1}). */
  private static final Pattern LIBRARY_NAME = Pattern.compile(".*\\.(dll|dylib|so(\\.\\d+)*)");

  private Pkcs11Library() {}

  /**
   * Comprueba la ruta y la resuelve a su ubicación real.
   *
   * @param library ruta indicada por el usuario o la configuración
   * @return ruta real, sin enlaces simbólicos
   * @throws SigningException si la ruta no es aceptable
   */
  static Path validate(Path library) {
    return validate(library, LibrarySignature.forThisSystem());
  }

  /**
   * Comprueba la ruta y la firma de código, y resuelve la ruta a su ubicación real.
   *
   * @param library ruta indicada por el usuario o la configuración
   * @param signature comprobación de la firma de código
   * @return ruta real, sin enlaces simbólicos
   * @throws SigningException si la ruta o la firma no son aceptables
   */
  static Path validate(Path library, LibrarySignature signature) {
    if (!library.isAbsolute()) {
      throw new SigningException(
          tr("La ruta de la librería PKCS#11 debe ser absoluta: %s", library));
    }
    requireLocalAndPlain(library);
    requireLibraryName(library);
    if (!Files.isRegularFile(library) || !Files.isReadable(library)) {
      throw new SigningException(tr("No se encontró la librería PKCS#11: %s", library));
    }
    Path real;
    try {
      real = library.toRealPath();
    } catch (IOException e) {
      throw new SigningException(tr("No se pudo acceder a la librería PKCS#11: %s", library), e);
    }
    // Se comprueban la ruta, el nombre y la firma del archivo real, el mismo que después se carga:
    // un enlace limpio puede apuntar a una ruta de red o con comillas.
    requireLocalAndPlain(real);
    requireLibraryName(real);
    signature.check(real);
    return real;
  }

  /**
   * La ruta no es de red ni tiene comillas o caracteres de control. Una ruta de red
   * (\\\\servidor\\recurso, o con prefijo de dispositivo \\\\?\\) haría que Windows se conecte y
   * entregue las credenciales del usuario; DSS escribe la ruta entre comillas en la configuración
   * de SunPKCS11, así que una comilla o un salto de línea agregarían opciones a esa configuración.
   */
  private static void requireLocalAndPlain(Path path) {
    String text = path.toString();
    if (text.startsWith("\\\\") || text.startsWith("//")) {
      throw new SigningException(
          tr("La librería PKCS#11 tiene que estar en este equipo, no en la red: %s", path));
    }
    if (text.chars().anyMatch(character -> character == '"' || Character.isISOControl(character))) {
      throw new SigningException(
          tr("La ruta de la librería PKCS#11 tiene caracteres no admitidos: %s", path));
    }
  }

  private static void requireLibraryName(Path path) {
    String fileName = String.valueOf(path.getFileName()).toLowerCase(Locale.ROOT);
    if (!LIBRARY_NAME.matcher(fileName).matches()) {
      throw new SigningException(
          tr("El archivo indicado no es una librería (.dll, .so o .dylib): %s", path));
    }
  }
}
