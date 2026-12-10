package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.domain.PdfDocument;
import java.io.IOException;
import java.nio.file.Path;

/** Lectura y escritura de documentos en disco. */
public interface DocumentFiles {

  /**
   * Lee un PDF.
   *
   * @param path archivo
   * @return el documento
   * @throws IOException si no se puede leer
   */
  PdfDocument read(Path path) throws IOException;

  /**
   * Ruta para guardar el documento firmado sin reemplazar ningún archivo existente.
   *
   * @param original documento original
   * @return ruta libre junto al original
   */
  Path signedPathFor(Path original);

  /**
   * Guarda el documento firmado sin reemplazar archivos existentes.
   *
   * @param path destino
   * @param document documento
   * @throws IOException si no se puede escribir o el archivo ya existe
   */
  void writeNew(Path path, PdfDocument document) throws IOException;
}
