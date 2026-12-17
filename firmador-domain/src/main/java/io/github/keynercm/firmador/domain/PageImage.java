package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.util.Arrays;
import java.util.Objects;

/** Página de un PDF dibujada como imagen PNG, para mostrarla en pantalla. */
public final class PageImage {

  private final byte[] png;
  private final int widthPixels;
  private final int heightPixels;

  /**
   * Crea la imagen de la página.
   *
   * @param png imagen PNG; se copia
   * @param widthPixels ancho en píxeles
   * @param heightPixels alto en píxeles
   */
  public PageImage(byte[] png, int widthPixels, int heightPixels) {
    Objects.requireNonNull(png, "png");
    if (png.length == 0 || widthPixels <= 0 || heightPixels <= 0) {
      throw new IllegalArgumentException(tr("La imagen de la página está vacía"));
    }
    this.png = png.clone();
    this.widthPixels = widthPixels;
    this.heightPixels = heightPixels;
  }

  /**
   * Copia de la imagen PNG.
   *
   * @return los bytes
   */
  public byte[] png() {
    return png.clone();
  }

  /**
   * Ancho en píxeles.
   *
   * @return el ancho
   */
  public int widthPixels() {
    return widthPixels;
  }

  /**
   * Alto en píxeles.
   *
   * @return el alto
   */
  public int heightPixels() {
    return heightPixels;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof PageImage that
        && widthPixels == that.widthPixels
        && heightPixels == that.heightPixels
        && Arrays.equals(png, that.png);
  }

  @Override
  public int hashCode() {
    return Objects.hash(Arrays.hashCode(png), widthPixels, heightPixels);
  }

  @Override
  public String toString() {
    return "PageImage[" + widthPixels + "x" + heightPixels + ", " + png.length + " bytes]";
  }
}
