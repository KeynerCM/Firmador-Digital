package io.github.keynercm.firmador.domain;

import java.util.Set;

/** Puerto que revisa si un PDF tiene contenido activo antes de firmarlo. */
public interface PdfContentInspector {

  /**
   * Busca contenido activo en el documento.
   *
   * @param document documento a revisar
   * @return tipos de contenido activo encontrados; vacío si no hay
   * @throws SigningException si el documento no se puede abrir
   */
  Set<ActiveContent> inspect(PdfDocument document);
}
