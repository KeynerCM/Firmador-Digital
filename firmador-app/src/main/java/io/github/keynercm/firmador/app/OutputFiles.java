package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/** Reglas para nombrar y escribir el PDF firmado sin perder ni sobrescribir archivos por error. */
final class OutputFiles {

  static final String SIGNED_SUFFIX = "-firmado";

  /** Sufijo del documento con las firmas ampliadas a largo plazo. */
  static final String LONG_TERM_SUFFIX = "-lta";

  /** Cantidad máxima de nombres alternativos que se prueban para no sobrescribir. */
  static final int MAX_ALTERNATIVE_NAMES = 99;

  private OutputFiles() {}

  /**
   * Ruta junto al original con un sufijo antes de la extensión {@code .pdf}.
   *
   * @param input documento original
   * @param suffix sufijo, por ejemplo {@code -lta}
   * @return ruta de salida
   */
  static Path withSuffix(Path input, String suffix) {
    return input.resolveSibling(baseName(input) + suffix + ".pdf");
  }

  /**
   * Nombre del archivo sin la extensión {@code .pdf}.
   *
   * @param input archivo
   * @return nombre base
   */
  static String baseName(Path input) {
    String name = String.valueOf(input.getFileName());
    return name.toLowerCase(Locale.ROOT).endsWith(".pdf")
        ? name.substring(0, name.length() - ".pdf".length())
        : name;
  }

  /**
   * Primera ruta libre a partir de la indicada: la misma, o con « (2)», « (3)»… antes de la
   * extensión.
   *
   * @param candidate ruta deseada, terminada en {@code .pdf}
   * @return ruta que no existe todavía, o la última probada si todas existen
   */
  static Path freePath(Path candidate) {
    String base = baseName(candidate);
    Path result = candidate;
    for (int index = 2; Files.exists(result) && index <= MAX_ALTERNATIVE_NAMES; index++) {
      result = candidate.resolveSibling(base + " (" + index + ").pdf");
    }
    return result;
  }

  /**
   * Ruta predeterminada del documento firmado: junto al original, con el sufijo {@code -firmado}.
   *
   * @param input documento original
   * @return ruta de salida
   */
  static Path defaultOutput(Path input) {
    return withSuffix(input, SIGNED_SUFFIX);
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
          tr(
              "El archivo de salida ya existe: %s. Use --sobrescribir para reemplazarlo.",
              absolute));
    }
    Path directory = absolute.getParent();
    if (directory == null) {
      throw new IOException(tr("Ruta de salida inválida: %s", absolute));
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
