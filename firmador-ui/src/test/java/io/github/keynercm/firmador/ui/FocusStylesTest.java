package io.github.keynercm.firmador.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** El anillo de foco se ve en todas partes (auditoría v2, V2-M3; WCAG 2.2, 1.4.11). */
class FocusStylesTest {

  private static String css() throws IOException {
    try (InputStream in =
        FocusStylesTest.class.getResourceAsStream("/io/github/keynercm/firmador/ui/firmador.css")) {
      assertThat(in).isNotNull();
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static String token(String css, String name) {
    Matcher matcher = Pattern.compile(Pattern.quote(name) + ":\\s*(#[0-9a-fA-F]{6})").matcher(css);
    assertThat(matcher.find()).as(name).isTrue();
    return matcher.group(1);
  }

  @Test
  void aSelectedChoiceKeepsItsFocusRing() throws IOException {
    String css = css();
    int selected = css.indexOf(".choice:selected {");
    int focused = css.indexOf(".choice:selected:focused");

    assertThat(selected).isNotNegative();
    assertThat(focused).isGreaterThan(selected);
    assertThat(css.substring(focused, css.indexOf('}', focused))).contains("-fd-focus");
  }

  @Test
  void theRingOnTheNavyBarsHasEnoughContrastInBothThemes() throws IOException {
    String css = css();
    String ring = token(css, "-fd-focus-on-dark");
    String lightNavy = token(css, "-fd-navy-700");
    String darkNavy = token(css.substring(css.indexOf(".root.tema-oscuro")), "-fd-navy-700");

    assertThat(css).contains(".app-header .segment:focused", ".floating-bar .button:focused");
    assertThat(contrast(ring, lightNavy)).isGreaterThanOrEqualTo(3.0);
    assertThat(contrast(ring, darkNavy)).isGreaterThanOrEqualTo(3.0);
    // El azul del tema claro no alcanzaba sobre el encabezado.
    assertThat(contrast(token(css, "-fd-focus"), lightNavy)).isLessThan(3.0);
  }

  /** Relación de contraste de WCAG entre dos colores #rrggbb. */
  private static double contrast(String first, String second) {
    double a = luminance(first);
    double b = luminance(second);
    return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
  }

  private static double luminance(String hex) {
    double[] channels = new double[3];
    for (int i = 0; i < 3; i++) {
      double value = Integer.parseInt(hex.substring(1 + 2 * i, 3 + 2 * i), 16) / 255.0;
      channels[i] = value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
    return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2];
  }
}
