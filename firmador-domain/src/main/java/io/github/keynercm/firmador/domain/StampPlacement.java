package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

/**
 * Ubicación del sello en el documento, en puntos con origen en la esquina superior izquierda de la
 * página (como lo ve el usuario).
 *
 * @param page número de página, desde 1
 * @param x distancia desde el borde izquierdo de la página
 * @param y distancia desde el borde superior de la página
 * @param width ancho del sello; el alto se deriva de la proporción de la plantilla
 */
public record StampPlacement(int page, double x, double y, double width) {

  /** Valida la ubicación. */
  public StampPlacement {
    if (page < 1) {
      throw new IllegalArgumentException(tr("La página debe ser 1 o mayor"));
    }
    if (!Double.isFinite(x) || !Double.isFinite(y) || x < 0 || y < 0) {
      throw new IllegalArgumentException(tr("La posición del sello no puede ser negativa"));
    }
    if (!(Double.isFinite(width) && width > 0 && width <= StampTemplate.MAX_SIZE)) {
      throw new IllegalArgumentException(tr("El ancho del sello debe estar entre 0 y 600 puntos"));
    }
  }

  /**
   * Alto del sello al colocar la plantilla con este ancho.
   *
   * @param template plantilla que se coloca
   * @return alto en puntos
   */
  public double heightFor(StampTemplate template) {
    return width / template.aspectRatio();
  }
}
