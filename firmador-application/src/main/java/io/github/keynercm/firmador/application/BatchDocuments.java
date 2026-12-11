package io.github.keynercm.firmador.application;

import io.github.keynercm.firmador.domain.PdfDocument;
import java.io.IOException;

/**
 * Acceso a los documentos de un lote: se leen y se guardan de a uno para no cargar todo el lote en
 * memoria.
 *
 * @param <I> identificador de cada documento, por ejemplo una ruta
 */
public interface BatchDocuments<I> {

  /**
   * Nombre para mostrar del documento.
   *
   * @param item documento
   * @return el nombre
   */
  String name(I item);

  /**
   * Lee el documento.
   *
   * @param item documento
   * @return su contenido
   * @throws IOException si no se puede leer
   */
  PdfDocument read(I item) throws IOException;

  /**
   * Guarda el documento firmado sin reemplazar archivos existentes.
   *
   * @param item documento original
   * @param signed documento firmado
   * @return descripción de dónde quedó, para el informe del lote
   * @throws IOException si no se puede guardar
   */
  String write(I item, PdfDocument signed) throws IOException;
}
