package io.github.keynercm.firmador.domain;

import java.util.List;
import java.util.Objects;

/**
 * Posición del sello que se adapta a cada documento de un lote (RF-07): la página se cuenta desde
 * el inicio o desde el final, y la posición es una proporción del espacio libre de la página, así
 * que un sello «abajo a la derecha» queda abajo a la derecha en cualquier tamaño de hoja.
 *
 * @param page número de página, desde 1
 * @param fromEnd si la página se cuenta desde el final (1 = última página)
 * @param xRatio posición horizontal: 0 = borde izquierdo, 1 = borde derecho
 * @param yRatio posición vertical: 0 = borde superior, 1 = borde inferior
 * @param width ancho deseado del sello en puntos; se reduce si no cabe en la página
 */
public record RelativeStampPosition(
    int page, boolean fromEnd, double xRatio, double yRatio, double width) {

  /** Valida la posición. */
  public RelativeStampPosition {
    if (page < 1) {
      throw new IllegalArgumentException("La página debe ser 1 o mayor");
    }
    if (!inUnitRange(xRatio) || !inUnitRange(yRatio)) {
      throw new IllegalArgumentException("La posición relativa debe estar entre 0 y 1");
    }
    if (!(Double.isFinite(width) && width > 0 && width <= StampTemplate.MAX_SIZE)) {
      throw new IllegalArgumentException("El ancho del sello debe estar entre 0 y 600 puntos");
    }
  }

  /**
   * Toma la posición de un sello ya ubicado en una página, para repetirla en otros documentos.
   *
   * @param placement ubicación en la página de referencia
   * @param pageSize tamaño de esa página
   * @param height alto del sello en puntos
   * @param pageCount cantidad de páginas del documento de referencia
   * @return posición relativa; si el sello está en la última página se cuenta desde el final
   */
  public static RelativeStampPosition from(
      StampPlacement placement, PageSize pageSize, double height, int pageCount) {
    Objects.requireNonNull(placement, "placement");
    Objects.requireNonNull(pageSize, "pageSize");
    boolean last = placement.page() == pageCount;
    return new RelativeStampPosition(
        last ? 1 : placement.page(),
        last,
        ratio(placement.x(), pageSize.width() - placement.width()),
        ratio(placement.y(), pageSize.height() - height),
        placement.width());
  }

  /**
   * Ubica el sello en un documento concreto.
   *
   * @param pages tamaños de las páginas del documento
   * @param template plantilla del sello, para conocer su proporción
   * @return ubicación dentro de la página elegida
   * @throws SigningException si el documento no tiene la página pedida
   */
  public StampPlacement placementIn(List<PageSize> pages, StampTemplate template) {
    Objects.requireNonNull(pages, "pages");
    Objects.requireNonNull(template, "template");
    if (page > pages.size()) {
      throw new SigningException(
          "El documento tiene "
              + pages.size()
              + (pages.size() == 1 ? " página" : " páginas")
              + "; no existe la página "
              + describePage()
              + ".");
    }
    int number = fromEnd ? pages.size() - page + 1 : page;
    PageSize size = pages.get(number - 1);
    double fitted = Math.min(width, Math.min(size.width(), size.height() * template.aspectRatio()));
    double height = fitted / template.aspectRatio();
    return new StampPlacement(
        number,
        xRatio * Math.max(0, size.width() - fitted),
        yRatio * Math.max(0, size.height() - height),
        fitted);
  }

  /**
   * Descripción de la página para el usuario.
   *
   * @return por ejemplo «última», «penúltima», «3» o «2 desde el final»
   */
  public String describePage() {
    if (!fromEnd) {
      return String.valueOf(page);
    }
    return switch (page) {
      case 1 -> "última";
      case 2 -> "penúltima";
      default -> page + " desde el final";
    };
  }

  private static double ratio(double offset, double free) {
    return free <= 0 ? 0 : Math.max(0, Math.min(1, offset / free));
  }

  private static boolean inUnitRange(double value) {
    return Double.isFinite(value) && value >= 0 && value <= 1;
  }
}
