package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.util.List;
import java.util.Objects;

/**
 * Plantilla de sello visible: tamaño y elementos (textos, imágenes y líneas).
 *
 * @param name nombre para mostrar, por ejemplo "Vicepresidencia"
 * @param width ancho del sello en puntos
 * @param height alto del sello en puntos
 * @param elements elementos, dibujados en orden
 */
public record StampTemplate(String name, double width, double height, List<StampElement> elements) {

  /** Medida máxima del sello en puntos (unos 21 cm). */
  public static final double MAX_SIZE = 600;

  /** Lado mínimo del sello, en puntos. */
  public static final double MIN_SIZE = 1;

  /** Cantidad máxima de elementos. */
  public static final int MAX_ELEMENTS = 20;

  /** Valida la plantilla y copia la lista de elementos. */
  public StampTemplate {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(elements, "elements");
    if (name.isBlank() || name.length() > 80) {
      throw new IllegalArgumentException(
          tr("El nombre de la plantilla debe tener entre 1 y 80 caracteres"));
    }
    // Al menos un punto por lado: un sello de medidas casi nulas no se puede dibujar ni ver.
    if (!(width >= MIN_SIZE && width <= MAX_SIZE && height >= MIN_SIZE && height <= MAX_SIZE)) {
      throw new IllegalArgumentException(tr("El sello debe medir entre 1 y 600 puntos por lado"));
    }
    elements = List.copyOf(elements);
    if (elements.isEmpty() || elements.size() > MAX_ELEMENTS) {
      throw new IllegalArgumentException(tr("La plantilla debe tener entre 1 y 20 elementos"));
    }
    for (StampElement element : elements) {
      if (!element.box().fitsWithin(width, height)) {
        throw new IllegalArgumentException(tr("Un elemento se sale del sello: %s", element.box()));
      }
    }
  }

  /**
   * Proporción ancho / alto, que se respeta al colocar el sello.
   *
   * @return la proporción
   */
  public double aspectRatio() {
    return width / height;
  }
}
