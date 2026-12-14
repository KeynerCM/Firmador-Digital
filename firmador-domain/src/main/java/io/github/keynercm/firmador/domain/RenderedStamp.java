package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.util.Arrays;
import java.util.Objects;

/**
 * Sello ya dibujado como imagen PNG, listo para incrustarse como apariencia de la firma.
 *
 * <p>Inmutable: la imagen se copia al crear el objeto y al leerla.
 */
public final class RenderedStamp {

  private final byte[] png;
  private final StampPlacement placement;
  private final double height;

  /**
   * Crea el sello dibujado.
   *
   * @param png imagen PNG del sello completo; se copia
   * @param placement ubicación en el documento
   * @param height alto del sello en puntos
   */
  public RenderedStamp(byte[] png, StampPlacement placement, double height) {
    Objects.requireNonNull(png, "png");
    this.placement = Objects.requireNonNull(placement, "placement");
    if (png.length == 0) {
      throw new IllegalArgumentException(tr("La imagen del sello está vacía"));
    }
    if (!(height > 0 && Double.isFinite(height))) {
      throw new IllegalArgumentException(tr("El alto del sello debe ser positivo"));
    }
    this.png = png.clone();
    this.height = height;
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
   * Ubicación del sello.
   *
   * @return la ubicación
   */
  public StampPlacement placement() {
    return placement;
  }

  /**
   * Alto del sello en puntos.
   *
   * @return el alto
   */
  public double height() {
    return height;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof RenderedStamp that
        && Arrays.equals(png, that.png)
        && placement.equals(that.placement)
        && Double.compare(height, that.height) == 0;
  }

  @Override
  public int hashCode() {
    return Objects.hash(Arrays.hashCode(png), placement, height);
  }

  @Override
  public String toString() {
    return "RenderedStamp[" + png.length + " bytes, " + placement + "]";
  }
}
