package io.github.keynercm.firmador.ui.view;

import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;

/**
 * Banda índigo de Inicio: el título, fino y blanco, a la izquierda; a la derecha tres ondas (rosa,
 * lavanda y celeste) que bajan desde el borde superior hasta el derecho.
 *
 * <p>Las ondas empiezan siempre a la derecha del título: el blanco sobre ellas no llega a 4.5:1,
 * así que nunca hay texto encima. Son decorativas: no reciben el puntero ni el foco y el lector de
 * pantalla las ignora.
 */
final class WaveBand extends Pane {

  /** Alto de la banda cuando el título cabe en una línea. */
  static final double HEIGHT = 168;

  private static final double PADDING = 40;
  private static final double TITLE_GAP = 32;

  private final Label title;
  private final List<Path> waves;

  WaveBand(String text) {
    getStyleClass().add("home-band");
    title = new Label(text);
    title.getStyleClass().add("home-title");
    title.setWrapText(true);
    waves = List.of(wave("wave-pink"), wave("wave-lavender"), wave("wave-sky"));
    getChildren().addAll(waves);
    getChildren().add(title);
    Rectangle clip = new Rectangle();
    clip.widthProperty().bind(widthProperty());
    clip.heightProperty().bind(heightProperty());
    setClip(clip);
    setMinHeight(HEIGHT);
  }

  /** {@return el título de la banda} */
  Label title() {
    return title;
  }

  private static Path wave(String styleClass) {
    Path path = new Path();
    path.getStyleClass().add(styleClass);
    path.setManaged(false);
    path.setMouseTransparent(true);
    path.setFocusTraversable(false);
    return path;
  }

  @Override
  protected double computePrefHeight(double width) {
    double titleWidth = titleWidth(width > 0 ? width : getWidth());
    return Math.max(HEIGHT, title.prefHeight(titleWidth) + 2 * PADDING);
  }

  /** El título ocupa como mucho la mitad izquierda, sin contar el margen. */
  private double titleWidth(double width) {
    double available = Math.max(0, width / 2 - PADDING);
    return Math.min(title.prefWidth(-1), available);
  }

  @Override
  protected void layoutChildren() {
    double width = getWidth();
    double height = getHeight();
    double titleWidth = titleWidth(width);
    double titleHeight = title.prefHeight(titleWidth);
    title.resizeRelocate(
        PADDING, Math.max(PADDING / 2, height - PADDING - titleHeight), titleWidth, titleHeight);

    double start = Math.max(PADDING + titleWidth + TITLE_GAP, width * 0.5);
    double span = Math.max(0, width - start);
    for (int i = 0; i < waves.size(); i++) {
      draw(waves.get(i), start + i * span * 0.2, width, height, span, i);
    }
  }

  /**
   * Una onda: entra fina por el borde superior en {@code top}, baja casi recta y se abre hacia el
   * borde derecho, por donde sale más ancha. La primera (rosa) sale más abajo y es la más ancha.
   */
  private static void draw(Path path, double top, double width, double height, double span, int i) {
    double thickness = span * (0.1 - 0.015 * i);
    double exit = height * (0.58 - 0.24 * i);
    double edge = height * (0.34 - 0.06 * i);
    double run = width - top;
    path.getElements()
        .setAll(
            new MoveTo(top, 0),
            new LineTo(top + thickness, 0),
            new CubicCurveTo(
                top + thickness, exit * 0.75, top + thickness + run * 0.25, exit, width, exit),
            new LineTo(width, exit + edge),
            new CubicCurveTo(top + run * 0.2, exit + edge, top, (exit + edge) * 0.7, top, 0),
            new ClosePath());
  }
}
