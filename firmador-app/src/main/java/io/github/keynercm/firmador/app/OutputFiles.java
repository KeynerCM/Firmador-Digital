package io.github.keynercm.firmador.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/** Reglas para nombrar y escribir el PDF firmado sin perder ni sobrescribir archivos por error. */
final class OutputFiles {

  static final String SIGNED_SUFFIX = "-firmado";

  private OutputFiles() {}

  /**
   * Ruta predeterminada del documento firmado: junto al original, con el sufijo {@code -firmado}.
   *
   * @param input documento original
   * @return ruta de salida
   */
  static Path defaultOutput(Path input) {
    String name = String.valueOf(input.getFileName());
    String base =
        name.toLowerCase(Locale.ROOT).endsWith(".pdf")
            ? name.substring(0, name.length() - ".pdf".length())
            : name;
    return input.resolveSibling(base + SIGNED_SUFFIX + ".pdf");
  }

  /**
   * Escribe el archivo de forma atómica: primero en un temporal de la misma carpeta y luego lo
   * mueve, para no dejar archivos a medio escribir.
   *
   * @param target ruta final
   * @param content contenido
   * @param overwrite si se permite reemplazar un archivo existente
   * @throws IOException si no se puede escribir o el archivo existe y no se permite reemplazarlo
   */
  static void writeAtomically(Path target, byte[] content, boolean overwrite) throws IOException {
    Path absolute = target.toAbsolutePath();
    if (!overwrite && Files.exists(absolute)) {
      throw new IOException(
          "El archivo de salida ya existe: "
              + absolute
              + ". Use --sobrescribir para reemplazarlo.");
    }
    Path directory = absolute.getParent();
    if (directory == null) {
      throw new IOException("Ruta de salida inválida: " + absolute);
    }
    Path temporary = Files.createTempFile(directory, ".firmador-", ".tmp");
    try {
      Files.write(temporary, content);
      if (overwrite) {
        Files.move(
            temporary,
            absolute,
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING);
      } else {
        Files.move(temporary, absolute, StandardCopyOption.ATOMIC_MOVE);
      }
    } finally {
      Files.deleteIfExists(temporary);
    }
  }
}
