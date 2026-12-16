package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.domain.PdfDocument;
import java.io.IOException;
import java.nio.file.Path;

/** Lectura y escritura de documentos en disco. */
public interface DocumentFiles {

  /**
   * SHA-256 de un archivo, para saber si cambió. Por omisión lo lee entero; la implementación de
   * disco lo calcula leyendo por partes, sin cargarlo en memoria.
   *
   * @param path archivo
   * @return el resumen en hexadecimal en minúsculas
   * @throws IOException si no existe o no se puede leer
   */
  default String sha256(Path path) throws IOException {
    return read(path).sha256();
  }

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
   * Ruta para guardar el documento con las firmas ampliadas a largo plazo, sin reemplazar ningún
   * archivo existente.
   *
   * @param original documento original
   * @return ruta libre junto al original, con el sufijo {@code -lta}
   */
  Path extendedPathFor(Path original);

  /**
   * Guarda un informe en la ruta que eligió el usuario en el diálogo de guardar, que ya le preguntó
   * si quería reemplazar el archivo.
   *
   * @param path destino
   * @param content contenido del informe
   * @throws IOException si no se puede escribir
   */
  void writeReport(Path path, byte[] content) throws IOException;

  /**
   * Ruta libre para el documento firmado dentro de una carpeta elegida por el usuario.
   *
   * @param folder carpeta de destino
   * @param original documento original
   * @return ruta libre en la carpeta, con el sufijo {@code -firmado}
   */
  Path signedPathIn(Path folder, Path original);

  /**
   * Guarda un documento en la ruta que eligió el usuario en el diálogo de guardar, que ya le
   * preguntó si quería reemplazar el archivo. Nunca reemplaza el documento de origen.
   *
   * @param path destino elegido
   * @param document documento
   * @throws IOException si no se puede escribir
   */
  void writeChosen(Path path, PdfDocument document) throws IOException;

  /**
   * Guarda el documento firmado sin reemplazar archivos existentes.
   *
   * @param path destino
   * @param document documento
   * @throws IOException si no se puede escribir o el archivo ya existe
   */
  void writeNew(Path path, PdfDocument document) throws IOException;
}
