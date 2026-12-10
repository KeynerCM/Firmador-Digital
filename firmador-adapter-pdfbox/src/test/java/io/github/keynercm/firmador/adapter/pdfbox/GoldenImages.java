package io.github.keynercm.firmador.adapter.pdfbox;

import java.awt.image.BufferedImage;

/**
 * Comparación tolerante de imágenes de referencia (el suavizado del texto varía entre sistemas).
 */
final class GoldenImages {

  /** Diferencia máxima por canal para considerar dos píxeles iguales. */
  static final int CHANNEL_TOLERANCE = 64;

  /** Proporción máxima de píxeles distintos aceptada. */
  static final double MAX_DIFFERENT_PIXEL_RATIO = 0.01;

  private GoldenImages() {}

  static double differentPixelRatio(BufferedImage expected, BufferedImage actual) {
    long different = 0;
    for (int y = 0; y < expected.getHeight(); y++) {
      for (int x = 0; x < expected.getWidth(); x++) {
        if (!similar(expected.getRGB(x, y), actual.getRGB(x, y))) {
          different++;
        }
      }
    }
    return (double) different / ((long) expected.getWidth() * expected.getHeight());
  }

  private static boolean similar(int first, int second) {
    for (int shift = 0; shift <= 24; shift += 8) {
      int a = (first >>> shift) & 0xFF;
      int b = (second >>> shift) & 0xFF;
      if (Math.abs(a - b) > CHANNEL_TOLERANCE) {
        return false;
      }
    }
    return true;
  }
}
