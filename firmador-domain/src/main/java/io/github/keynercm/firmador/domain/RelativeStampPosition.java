package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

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
      throw new IllegalArgumentException(tr("La página debe ser 1 o mayor"));
    }
    if (!inUnitRange(xRatio) || !inUnitRange(yRatio)) {
      throw new IllegalArgumentException(tr("La posición relativa debe estar entre 0 y 1"));
    }
    if (!(Double.isFinite(width) && width > 0 && width <= StampTemplate.MAX_SIZE)) {
      throw new IllegalArgumentException(tr("El ancho del sello debe estar entre 0 y 600 puntos"));
    }
  }

  /** Margen de las posiciones predefinidas respecto del borde, en puntos. */
  public static final double MARGIN = 36;

  /** Posiciones predefinidas del sello. */
  public enum Anchor {
    /** Abajo a la derecha, donde suelen ir las firmas. */
    BOTTOM_RIGHT(Edge.END, Edge.END),
    /** Abajo a la izquierda. */
    BOTTOM_LEFT(Edge.START, Edge.END),
    /** Arriba a la derecha. */
    TOP_RIGHT(Edge.END, Edge.START),
    /** Arriba a la izquierda. */
    TOP_LEFT(Edge.START, Edge.START),
    /** Centrado en la página. */
    CENTER(Edge.MIDDLE, Edge.MIDDLE);

    private final Edge horizontal;
    private final Edge vertical;

    Anchor(Edge horizontal, Edge vertical) {
      this.horizontal = horizontal;
      this.vertical = vertical;
    }
  }

  private enum Edge {
    START,
    MIDDLE,
    END
  }

  /** Página de referencia (carta) con la que se convierte el margen en proporción. */
  private static final PageSize REFERENCE = new PageSize(612, 792);

  /**
   * Posición predefinida con un margen de {@value #MARGIN} puntos en una hoja carta.
   *
   * @param anchor posición en la página
   * @param page número de página, desde 1
   * @param fromEnd si la página se cuenta desde el final
   * @param width ancho del sello en puntos
   * @param height alto del sello en puntos
   * @return la posición relativa
   */
  public static RelativeStampPosition anchored(
      Anchor anchor, int page, boolean fromEnd, double width, double height) {
    Objects.requireNonNull(anchor, "anchor");
    return new RelativeStampPosition(
        page,
        fromEnd,
        edgeRatio(anchor.horizontal, REFERENCE.width() - width),
        edgeRatio(anchor.vertical, REFERENCE.height() - height),
        width);
  }

  private static double edgeRatio(Edge edge, double free) {
    if (edge == Edge.MIDDLE) {
      return 0.5;
    }
    double margin = free <= 2 * MARGIN ? 0 : MARGIN / free;
    return edge == Edge.START ? margin : 1 - margin;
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
    if (!(Double.isFinite(height) && height > 0) || pageCount < 1) {
      throw new IllegalArgumentException(
          tr("El alto del sello y la cantidad de páginas deben ser positivos"));
    }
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
          pages.size() == 1
              ? tr("El documento tiene 1 página; no existe la página %s.", describePage())
              : tr(
                  "El documento tiene %d páginas; no existe la página %s.",
                  pages.size(), describePage()));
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
      case 1 -> tr("última");
      case 2 -> tr("penúltima");
      default -> tr("%d desde el final", page);
    };
  }

  private static double ratio(double offset, double free) {
    return free <= 0 ? 0 : Math.max(0, Math.min(1, offset / free));
  }

  private static boolean inUnitRange(double value) {
    return Double.isFinite(value) && value >= 0 && value <= 1;
  }
}
