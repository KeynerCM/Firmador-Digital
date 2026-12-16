package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.domain.PdfDocument;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * Lectura acotada de archivos del usuario (amenazas T10 y T19): nunca carga en memoria más que el
 * límite de cada tipo de archivo.
 */
final class InputFiles {

  private InputFiles() {}

  /**
   * Lee un documento PDF de hasta {@link PdfDocument#MAX_SIZE_BYTES}.
   *
   * @param path archivo
   * @return el documento
   * @throws IOException si no es un archivo, no se puede leer o supera el máximo
   */
  static PdfDocument readPdf(Path path) throws IOException {
    return PdfDocument.of(
        String.valueOf(path.getFileName()),
        read(
            path,
            PdfDocument.MAX_SIZE_BYTES,
            tr("El documento supera el tamaño máximo de 100 MiB")));
  }

  /**
   * Lee un archivo de hasta {@code maxBytes}. Comprueba el límite al leer, no antes: así no importa
   * si el archivo crece entre la comprobación y la lectura.
   *
   * @param path archivo
   * @param maxBytes tamaño máximo
   * @param tooLarge mensaje si lo supera
   * @return el contenido
   * @throws IOException si no es un archivo, no se puede leer o supera el máximo
   */
  static byte[] read(Path path, long maxBytes, String tooLarge) throws IOException {
    if (!Files.isRegularFile(path)) {
      throw new NoSuchFileException(path.toString(), null, tr("No es un archivo"));
    }
    try (InputStream in = Files.newInputStream(path)) {
      byte[] content = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, maxBytes + 1));
      if (content.length > maxBytes) {
        throw new IOException(tooLarge);
      }
      return content;
    }
  }
}
