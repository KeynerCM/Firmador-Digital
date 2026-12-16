package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

/**
 * Tamaño visible de una página en puntos, ya considerando su rotación.
 *
 * @param width ancho
 * @param height alto
 */
public record PageSize(double width, double height) {

  /** Valida que las medidas sean positivas. */
  public PageSize {
    if (!(width > 0 && height > 0 && Double.isFinite(width) && Double.isFinite(height))) {
      throw new IllegalArgumentException(tr("El tamaño de página debe ser positivo"));
    }
  }
}
