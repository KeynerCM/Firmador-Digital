package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

/**
 * Rectángulo en puntos tipográficos (1/72 de pulgada) con origen en la esquina superior izquierda
 * del sello. Se usa para ubicar los elementos dentro de la plantilla.
 *
 * @param x distancia desde el borde izquierdo
 * @param y distancia desde el borde superior
 * @param width ancho
 * @param height alto
 */
public record StampBox(double x, double y, double width, double height) {

  /** Valida que el rectángulo tenga medidas finitas, no negativas y área positiva. */
  public StampBox {
    requireFinite(x, "x");
    requireFinite(y, "y");
    requireFinite(width, "width");
    requireFinite(height, "height");
    if (x < 0 || y < 0) {
      throw new IllegalArgumentException(tr("La posición no puede ser negativa"));
    }
    if (width <= 0 || height <= 0) {
      throw new IllegalArgumentException(tr("El ancho y el alto deben ser positivos"));
    }
  }

  /**
   * Indica si este rectángulo cabe completo dentro de un área del tamaño dado.
   *
   * @param areaWidth ancho del área
   * @param areaHeight alto del área
   * @return {@code true} si no se sale del área
   */
  public boolean fitsWithin(double areaWidth, double areaHeight) {
    return x + width <= areaWidth + EPSILON && y + height <= areaHeight + EPSILON;
  }

  private static final double EPSILON = 1e-6;

  private static void requireFinite(double value, String name) {
    if (!Double.isFinite(value)) {
      throw new IllegalArgumentException(tr("El valor %s debe ser un número finito", name));
    }
  }
}
