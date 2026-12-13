package io.github.keynercm.firmador.ui.viewmodel;

import io.github.keynercm.firmador.domain.PageSize;
import java.util.OptionalDouble;

/**
 * Guías de alineación al arrastrar el sello: sus bordes se atraen a los márgenes de la página y su
 * centro al centro de la página, como en las posiciones rápidas.
 *
 * @param x distancia del sello al borde izquierdo, en puntos, ya ajustada a una guía si la hay
 * @param y distancia del sello al borde superior, en puntos, ya ajustada a una guía si la hay
 * @param vertical posición horizontal de la guía vertical que se debe mostrar, si hay una
 * @param horizontal posición vertical de la guía horizontal que se debe mostrar, si hay una
 */
public record StampGuides(double x, double y, OptionalDouble vertical, OptionalDouble horizontal) {

  /** Diferencia por debajo de la cual una posición se considera sobre la guía, en puntos. */
  private static final double ON_GUIDE = 0.01;

  /** Sin guías: el sello queda donde se soltó. */
  public static StampGuides none(double x, double y) {
    return new StampGuides(x, y, OptionalDouble.empty(), OptionalDouble.empty());
  }

  /**
   * Ajusta la posición del sello a la guía más cercana de cada eje, si está a menos de {@code
   * tolerance} puntos.
   *
   * @param page tamaño de la página
   * @param x distancia deseada al borde izquierdo, en puntos
   * @param y distancia deseada al borde superior, en puntos
   * @param width ancho del sello, en puntos
   * @param height alto del sello, en puntos
   * @param margin margen de la página, en puntos
   * @param tolerance distancia máxima para atraer el sello, en puntos; 0 lo deja libre
   * @return la posición ajustada y las guías en las que quedó
   */
  public static StampGuides snap(
      PageSize page,
      double x,
      double y,
      double width,
      double height,
      double margin,
      double tolerance) {
    Axis horizontalAxis = Axis.of(x, width, page.width(), margin, tolerance);
    Axis verticalAxis = Axis.of(y, height, page.height(), margin, tolerance);
    return new StampGuides(
        horizontalAxis.position, verticalAxis.position, horizontalAxis.guide, verticalAxis.guide);
  }

  /**
   * Las guías en las que está el sello en su posición final, que puede diferir de la pedida si no
   * cabía en la página.
   *
   * @param page tamaño de la página
   * @param x distancia del sello al borde izquierdo, en puntos
   * @param y distancia del sello al borde superior, en puntos
   * @param width ancho del sello, en puntos
   * @param height alto del sello, en puntos
   * @param margin margen de la página, en puntos
   * @return la posición y las guías que coinciden con ella
   */
  public static StampGuides at(
      PageSize page, double x, double y, double width, double height, double margin) {
    return snap(page, x, y, width, height, margin, ON_GUIDE);
  }

  /**
   * Ajuste en un eje: el borde inicial al margen, el centro al centro y el borde final al margen.
   */
  private record Axis(double position, OptionalDouble guide) {

    static Axis of(double start, double size, double length, double margin, double tolerance) {
      double[] guides = {margin, length / 2, length - margin};
      double[] snapped = {margin, length / 2 - size / 2, length - margin - size};
      double best = tolerance;
      int chosen = -1;
      for (int index = 0; index < guides.length; index++) {
        double distance = Math.abs(start - snapped[index]);
        if (distance <= best) {
          best = distance;
          chosen = index;
        }
      }
      return chosen < 0
          ? new Axis(start, OptionalDouble.empty())
          : new Axis(snapped[chosen], OptionalDouble.of(guides[chosen]));
    }
  }
}
