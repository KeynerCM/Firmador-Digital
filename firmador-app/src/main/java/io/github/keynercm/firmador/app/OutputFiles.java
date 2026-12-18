package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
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
   * Escribe el archivo de forma atómica: primero en un temporal de la misma carpeta y luego lo pone
   * en su lugar, para no dejar archivos a medio escribir.
   *
   * <p>Sin permiso para reemplazar, el temporal se enlaza con el nombre final: crear el enlace
   * falla si el archivo ya existe, también si aparece mientras se escribe. Mover con {@code
   * ATOMIC_MOVE}, en cambio, reemplaza el archivo en Linux y macOS. Donde no hay enlaces (FAT,
   * algunas unidades de red) se mueve sin reemplazar. Con permiso, se mueve reemplazando, de forma
   * atómica si el sistema de archivos lo permite.
   *
   * @param target ruta final
   * @param content contenido
   * @param overwrite si se permite reemplazar un archivo existente
   * @throws IOException si no se puede escribir o el archivo existe y no se permite reemplazarlo
   */
  static void writeAtomically(Path target, byte[] content, boolean overwrite) throws IOException {
    Path absolute = target.toAbsolutePath();
    if (!overwrite && Files.exists(absolute, LinkOption.NOFOLLOW_LINKS)) {
      throw alreadyExists(absolute);
    }
    Path directory = absolute.getParent();
    if (directory == null) {
      throw new IOException(tr("Ruta de salida inválida: %s", absolute));
    }
    Path temporary = Files.createTempFile(directory, ".firmador-", ".tmp");
    try {
      Files.write(temporary, content);
      if (overwrite) {
        replace(temporary, absolute);
      } else {
        create(temporary, absolute);
      }
    } finally {
      Files.deleteIfExists(temporary);
    }
  }

  /**
   * Veces que se intenta reemplazar el archivo cuando Windows lo niega porque otro programa, por
   * ejemplo el antivirus, lo tiene abierto un momento después de escribirlo.
   */
  static final int REPLACE_ATTEMPTS = 10;

  /**
   * Mueve reemplazando, de forma atómica si se puede; si Windows niega el acceso, espera un poco
   * más cada vez y reintenta.
   */
  private static void replace(Path temporary, Path target) throws IOException {
    for (int attempt = 1; ; attempt++) {
      try {
        try {
          Files.move(
              temporary,
              target,
              StandardCopyOption.ATOMIC_MOVE,
              StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
          Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return;
      } catch (FileSystemException e) {
        // Acceso denegado o, sin subclase, archivo en uso por otro proceso: reintentable.
        boolean busy =
            e instanceof AccessDeniedException || e.getClass() == FileSystemException.class;
        if (!busy || attempt >= REPLACE_ATTEMPTS) {
          throw e;
        }
        try {
          Thread.sleep(50L * attempt);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
          InterruptedIOException stop = new InterruptedIOException(e.getMessage());
          stop.initCause(e);
          throw stop;
        }
      }
    }
  }

  private static void create(Path temporary, Path target) throws IOException {
    try {
      Files.createLink(target, temporary);
    } catch (UnsupportedOperationException | IOException e) {
      if (e instanceof FileAlreadyExistsException) {
        throw alreadyExists(target);
      }
      // Sin enlaces duros: se mueve sin reemplazar, que falla si el archivo ya existe.
      try {
        Files.move(temporary, target);
      } catch (FileAlreadyExistsException exists) {
        throw alreadyExists(target);
      }
    }
  }

  /**
   * Para la línea de comandos: falla antes de pedir el PIN o de consultar la red si la salida ya
   * existe y no se pidió reemplazarla.
   *
   * @param target ruta de salida
   * @param overwrite si se pidió {@code --sobrescribir}
   * @throws IOException si el archivo existe y no se puede reemplazar
   */
  static void requireWritable(Path target, boolean overwrite) throws IOException {
    Path absolute = target.toAbsolutePath();
    if (!overwrite && Files.exists(absolute, LinkOption.NOFOLLOW_LINKS)) {
      throw new IOException(
          tr(
              "El archivo de salida ya existe: %s. Use --sobrescribir para reemplazarlo.",
              absolute));
    }
  }

  /** Sin la opción de la línea de comandos: este mensaje también lo ve la ventana. */
  private static IOException alreadyExists(Path target) {
    return new IOException(tr("El archivo de salida ya existe: %s.", target));
  }
}
