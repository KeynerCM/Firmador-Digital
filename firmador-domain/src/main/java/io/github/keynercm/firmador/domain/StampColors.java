package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.util.regex.Pattern;

/** Validación de los colores de las plantillas de sello. */
final class StampColors {

  /** Color RGB opaco en formato {@code #RRGGBB}. */
  private static final Pattern HEX_COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");

  private StampColors() {}

  static void requireHex(String color) {
    if (!HEX_COLOR.matcher(color).matches()) {
      throw new IllegalArgumentException(tr("El color debe tener el formato #RRGGBB: %s", color));
    }
  }
}
