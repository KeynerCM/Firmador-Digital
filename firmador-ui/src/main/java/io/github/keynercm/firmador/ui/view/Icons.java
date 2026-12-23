package io.github.keynercm.firmador.ui.view;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

/** Íconos vectoriales propios (trazos sobre una grilla de 24 × 24), coloreados por CSS. */
final class Icons {

  static final String DOCUMENT = "M7 3h7l5 5v13H7z M14 3v5h5";
  static final String CARD = "M3 6h18v12H3z M3 10h18 M7 15h4";
  static final String PEN = "M4 20h16 M7 16l9-9 3 3-9 9H7z";
  static final String CHECK = "M5 12l5 5 9-10";
  static final String UPLOAD = "M12 16V5 M7 10l5-5 5 5 M5 19h14";
  static final String FOLDER = "M3 7h6l2 2h10v10H3z";
  static final String SHIELD = "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z M8.5 12l2.5 2.5 4.5-5";
  static final String CLOSE = "M6 6l12 12 M18 6L6 18";
  static final String WARNING = "M12 3l10 18H2z M12 10v5 M12 18v1";
  static final String LOCK = "M6 11h12v10H6z M8 11V7a4 4 0 0 1 8 0v4";
  static final String REFRESH = "M20 12a8 8 0 1 1-2.3-5.7 M20 4v4h-4";
  static final String STAMP = "M9 4h6v6l3 3H6l3-3z M5 16h14v3H5z";
  static final String LAYERS = "M12 3l9 5-9 5-9-5z M3 13l9 5 9-5";
  static final String DOWNLOAD = "M12 4v11 M7 10l5 5 5-5 M5 19h14";
  static final String CLOCK = "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z M12 7v5l3 3";
  static final String CHEVRON_DOWN = "M6 9l6 6 6-6";
  static final String SLIDERS = "M4 7h16 M4 17h16 M9 4v6 M15 14v6";
  static final String GLOBE =
      "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z M3 12h18 M12 3c3.5 3.5 3.5 14.5 0 18 M12 3c-3.5 3.5-3.5 14.5 0 18";
  static final String MOON = "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z";

  private Icons() {}

  /**
   * Crea un ícono de trazo.
   *
   * @param path trazado SVG en una grilla de 24 × 24
   * @param size tamaño final en píxeles
   * @param styleClass clase CSS para el color
   * @return el ícono
   */
  static Node icon(String path, double size, String styleClass) {
    SVGPath svg = new SVGPath();
    svg.setContent(path);
    svg.getStyleClass().addAll("icon", styleClass);
    double scale = size / 24.0;
    svg.setScaleX(scale);
    svg.setScaleY(scale);
    Group group = new Group(svg);
    group.setFocusTraversable(false);
    return group;
  }

  /**
   * Miniatura de página con un rectángulo en la posición del sello, para los botones de posición
   * rápida.
   *
   * @param stampX posición horizontal del sello (0 a 1)
   * @param stampY posición vertical del sello (0 a 1)
   * @return el gráfico
   */
  static Node pagePosition(double stampX, double stampY) {
    Rectangle page = new Rectangle(18, 24);
    page.getStyleClass().add("position-page");
    Rectangle stamp = new Rectangle(8, 4);
    stamp.getStyleClass().add("position-stamp");
    stamp.setX(1.5 + stampX * (18 - 8 - 3));
    stamp.setY(1.5 + stampY * (24 - 4 - 3));
    return new Group(page, stamp);
  }
}
