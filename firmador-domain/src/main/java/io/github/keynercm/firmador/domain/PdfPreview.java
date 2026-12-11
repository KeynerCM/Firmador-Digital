package io.github.keynercm.firmador.domain;

import java.util.List;

/** Puerto para mostrar un PDF: tamaño de sus páginas y cada página como imagen. */
public interface PdfPreview {

  /** Escala máxima admitida al dibujar una página (400 %). */
  double MAX_SCALE = 4.0;

  /**
   * Tamaño de cada página.
   *
   * @param document documento
   * @return tamaños en puntos, en orden
   * @throws SigningException si el documento no se puede abrir (dañado o con contraseña)
   */
  List<PageSize> pageSizes(PdfDocument document);

  /**
   * Dibuja una página.
   *
   * @param document documento
   * @param page número de página, desde 1
   * @param scale escala respecto de 72 ppp (1.0 = tamaño real), hasta {@link #MAX_SCALE}
   * @return la página dibujada
   * @throws SigningException si el documento no se puede abrir o la página no existe
   */
  PageImage renderPage(PdfDocument document, int page, double scale);
}
