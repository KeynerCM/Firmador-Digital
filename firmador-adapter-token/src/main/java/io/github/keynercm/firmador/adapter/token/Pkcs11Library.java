package io.github.keynercm.firmador.adapter.token;

import static io.github.keynercm.firmador.adapter.token.Texts.tr;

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
 * una librería plantada en el directorio de trabajo (<i>DLL hijacking</i>). En Windows, además,
 * debe tener una firma Authenticode válida ({@link LibrarySignature}).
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
    String fileName = String.valueOf(library.getFileName()).toLowerCase(Locale.ROOT);
    if (EXTENSIONS.stream().noneMatch(fileName::endsWith)) {
      throw new SigningException(
          tr("El archivo indicado no es una librería (.dll, .so o .dylib): %s", library));
    }
    if (!Files.isRegularFile(library) || !Files.isReadable(library)) {
      throw new SigningException(tr("No se encontró la librería PKCS#11: %s", library));
    }
    Path real;
    try {
      real = library.toRealPath();
    } catch (IOException e) {
      throw new SigningException(tr("No se pudo acceder a la librería PKCS#11: %s", library), e);
    }
    // Se comprueba el archivo real, el mismo que después se carga.
    signature.check(real);
    return real;
  }
}
