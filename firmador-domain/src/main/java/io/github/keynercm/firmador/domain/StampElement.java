package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.util.Arrays;
import java.util.Objects;

/** Elemento visual de una plantilla de sello. */
public sealed interface StampElement
    permits StampElement.Text, StampElement.Image, StampElement.Rule {

  /**
   * Rectángulo que ocupa el elemento dentro del sello.
   *
   * @return el rectángulo
   */
  StampBox box();

  /**
   * Texto con variables, por ejemplo {@code "{nombre}"} o {@code "Firmado el {fecha}"}.
   *
   * @param box rectángulo del texto; el texto se ajusta a su ancho
   * @param template texto con variables entre llaves
   * @param fontSize tamaño de letra en puntos
   * @param bold si va en negrita
   * @param color color {@code #RRGGBB}
   */
  record Text(StampBox box, String template, double fontSize, boolean bold, String color)
      implements StampElement {

    /** Tamaño de letra máximo admitido. */
    public static final double MAX_FONT_SIZE = 72;

    /** Longitud máxima del texto de la plantilla. */
    public static final int MAX_TEMPLATE_LENGTH = 200;

    /** Valida los datos del texto. */
    public Text {
      Objects.requireNonNull(box, "box");
      Objects.requireNonNull(template, "template");
      Objects.requireNonNull(color, "color");
      if (template.isBlank() || template.length() > MAX_TEMPLATE_LENGTH) {
        throw new IllegalArgumentException(
            tr("El texto debe tener entre 1 y %d caracteres", MAX_TEMPLATE_LENGTH));
      }
      if (!(fontSize > 0 && fontSize <= MAX_FONT_SIZE)) {
        throw new IllegalArgumentException(tr("El tamaño de letra debe estar entre 0 y 72 puntos"));
      }
      // Un control o un carácter de dirección (BiDi) haría que el sello muestre otra cosa que lo
      // que se ve al escribirlo.
      if (template
          .codePoints()
          .anyMatch(point ->
              Character.isISOControl(point) || Character.getType(point) == Character.FORMAT)) {
        throw new IllegalArgumentException(
            tr("El texto del sello tiene caracteres de control o de dirección"));
      }
      StampColors.requireHex(color);
    }
  }

  /** Imagen PNG o JPEG, por ejemplo un logo o una firma manuscrita escaneada. */
  final class Image implements StampElement {

    /** Tamaño máximo de cada imagen (2 MiB). */
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    /** Firma completa de un PNG (8 bytes). */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private final StampBox box;
    private final byte[] content;

    /**
     * Crea la imagen.
     *
     * @param box rectángulo de la imagen; se escala manteniendo la proporción
     * @param content bytes de la imagen PNG o JPEG; se copian
     */
    public Image(StampBox box, byte[] content) {
      this.box = Objects.requireNonNull(box, "box");
      Objects.requireNonNull(content, "content");
      if (content.length == 0 || content.length > MAX_BYTES) {
        throw new IllegalArgumentException(tr("La imagen debe pesar entre 1 byte y 2 MiB"));
      }
      if (!startsWith(content, PNG) && !startsWith(content, JPEG)) {
        throw new IllegalArgumentException(tr("La imagen debe ser PNG o JPEG"));
      }
      this.content = content.clone();
    }

    @Override
    public StampBox box() {
      return box;
    }

    /**
     * Copia de los bytes de la imagen.
     *
     * @return los bytes
     */
    public byte[] content() {
      return content.clone();
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof Image that
          && box.equals(that.box)
          && Arrays.equals(content, that.content);
    }

    @Override
    public int hashCode() {
      return 31 * box.hashCode() + Arrays.hashCode(content);
    }

    @Override
    public String toString() {
      return "Image[box=" + box + ", " + content.length + " bytes]";
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
      return content.length >= prefix.length
          && Arrays.equals(content, 0, prefix.length, prefix, 0, prefix.length);
    }
  }

  /**
   * Línea o barra rellena, por ejemplo el separador vertical del sello de FEITEC.
   *
   * @param box rectángulo relleno
   * @param color color {@code #RRGGBB}
   */
  record Rule(StampBox box, String color) implements StampElement {

    /** Valida los datos de la línea. */
    public Rule {
      Objects.requireNonNull(box, "box");
      Objects.requireNonNull(color, "color");
      StampColors.requireHex(color);
    }
  }
}
