package io.github.keynercm.firmador.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * El sistema de diseño cumple WCAG 2.2 AA en los dos temas: 4.5:1 para el texto y 3:1 para los
 * bordes de los controles, el foco y los íconos (1.4.3 y 1.4.11). Los colores salen de los tokens
 * de la hoja de estilos, así que la prueba sigue cualquier cambio de paleta.
 */
class TokenContrastTest {

  private static final double TEXT = 4.5;
  private static final double NON_TEXT = 3.0;

  /** Texto sobre su fondo: {primer plano, fondo}. */
  private static final List<String[]> TEXT_PAIRS =
      List.of(
          pair("-fd-text", "-fd-background"),
          pair("-fd-text", "-fd-surface"),
          pair("-fd-muted", "-fd-background"),
          pair("-fd-muted", "-fd-surface"),
          pair("-fd-muted", "-fd-surface-alt"),
          pair("-fd-muted", "-fd-subtle"),
          pair("-fd-placeholder", "-fd-surface"),
          pair("-fd-link", "-fd-surface"),
          pair("-fd-link", "-fd-background"),
          pair("-fd-link-strong", "-fd-primary-tint"),
          pair("-fd-link-strong", "-fd-choice-selected"),
          pair("-fd-accent", "-fd-surface"),
          pair("-fd-info-text", "-fd-primary-tint"),
          pair("-fd-on-primary", "-fd-primary"),
          pair("-fd-on-primary", "-fd-primary-strong"),
          pair("-fd-on-primary", "-fd-button-start"),
          pair("-fd-on-primary", "-fd-button-end"),
          pair("-fd-on-primary", "-fd-success"),
          pair("-fd-on-primary", "-fd-warning"),
          pair("-fd-on-primary", "-fd-error"),
          pair("-fd-sidebar-text", "-fd-sidebar"),
          pair("-fd-sidebar-muted", "-fd-sidebar"),
          pair("-fd-sidebar-selected-text", "-fd-sidebar-selected"),
          pair("-fd-band-text", "-fd-band"),
          pair("-fd-success-text", "-fd-surface"),
          pair("-fd-success-text", "-fd-success-tint"),
          pair("-fd-warning-text", "-fd-surface"),
          pair("-fd-warning-text", "-fd-warning-tint"),
          pair("-fd-error-text", "-fd-surface"),
          pair("-fd-error-text", "-fd-error-tint"),
          pair("-fd-on-floating", "-fd-floating"),
          pair("-fd-on-paper-muted", "-fd-paper"));

  /** Bordes de controles, foco e íconos sobre lo que los rodea. */
  private static final List<String[]> NON_TEXT_PAIRS =
      List.of(
          pair("-fd-control-border", "-fd-surface"),
          pair("-fd-control-border", "-fd-background"),
          pair("-fd-focus", "-fd-surface"),
          pair("-fd-focus", "-fd-background"),
          pair("-fd-focus-on-dark", "-fd-sidebar"),
          pair("-fd-focus-on-dark", "-fd-floating"),
          pair("-fd-sidebar-selected-text", "-fd-sidebar-selected"),
          pair("-fd-accent", "-fd-background"),
          pair("-fd-success-text", "-fd-background"),
          pair("-fd-warning-text", "-fd-background"),
          pair("-fd-error-text", "-fd-background"),
          pair("-fd-on-paper-accent", "-fd-paper"));

  private static String[] pair(String foreground, String background) {
    return new String[] {foreground, background};
  }

  private static String css() throws IOException {
    try (InputStream in =
        TokenContrastTest.class.getResourceAsStream(
            "/io/github/keynercm/firmador/ui/firmador.css")) {
      assertThat(in).isNotNull();
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  /** Cuerpo del bloque de reglas que empieza con {@code selector}. */
  private static String block(String css, String selector) {
    int start = css.indexOf(selector + " {");
    assertThat(start).as(selector).isNotNegative();
    return css.substring(start, css.indexOf("\n}", start));
  }

  /** Tokens #rrggbb del tema claro y, si se pide, los que el oscuro redefine encima. */
  private static Map<String, String> tokens(String css, boolean dark) {
    Map<String, String> tokens = new HashMap<>();
    read(block(css, ".root"), tokens);
    if (dark) {
      read(block(css, ".root.tema-oscuro"), tokens);
    }
    return tokens;
  }

  private static void read(String block, Map<String, String> into) {
    Matcher matcher = Pattern.compile("(-fd-[a-z-]+):\\s*(#[0-9a-fA-F]{6});").matcher(block);
    while (matcher.find()) {
      into.put(matcher.group(1), matcher.group(2));
    }
  }

  @Test
  void everyTextAndControlHasEnoughContrastInBothThemes() throws IOException {
    String css = css();
    List<String> failures = new ArrayList<>();
    for (boolean dark : new boolean[] {false, true}) {
      Map<String, String> tokens = tokens(css, dark);
      check(tokens, TEXT_PAIRS, TEXT, dark, failures);
      check(tokens, NON_TEXT_PAIRS, NON_TEXT, dark, failures);
    }
    assertThat(failures).isEmpty();
  }

  private static void check(
      Map<String, String> tokens,
      List<String[]> pairs,
      double minimum,
      boolean dark,
      List<String> failures) {
    for (String[] pair : pairs) {
      String foreground = tokens.get(pair[0]);
      String background = tokens.get(pair[1]);
      assertThat(foreground).as(pair[0]).isNotNull();
      assertThat(background).as(pair[1]).isNotNull();
      double ratio = contrast(foreground, background);
      if (ratio < minimum) {
        failures.add(
            String.format(
                "%s: %s sobre %s = %.2f (mínimo %.1f)",
                dark ? "oscuro" : "claro", pair[0], pair[1], ratio, minimum));
      }
    }
  }

  @Test
  void colorsLiveOnlyInTheTokens() throws IOException {
    String css = css();
    String rules =
        css.replace(block(css, ".root.tema-oscuro"), "")
            .replace(block(css, ".root"), "")
            .replaceAll("(?s)/\\*.*?\\*/", "");

    assertThat(rules).doesNotContainPattern("#[0-9a-fA-F]{3,6}\\b");
    assertThat(rules).doesNotContain("rgb(", "rgba(", "white", "black");
  }

  @Test
  void radiiFollowTheSystem() throws IOException {
    // Tarjetas 16, botones y campos 10, píldoras 999; casillas 6 y el borde interior del foco 8.
    Matcher matcher = Pattern.compile("radius:\\s*([0-9 ]+);").matcher(css());
    while (matcher.find()) {
      Matcher value = Pattern.compile("[0-9]+").matcher(matcher.group(1));
      while (value.find()) {
        assertThat(value.group()).isIn("6", "8", "10", "16", "999");
      }
    }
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
  void theBarsUseTheLightRingAndOutrankTheGeneralOne() throws IOException {
    String css = css();
    int general = css.indexOf(".toggle-button:focused");

    assertThat(block(css, ".sidebar .nav-item:focused")).contains("-fd-focus-on-dark");
    assertThat(block(css, ".floating-bar .button:focused")).contains("-fd-focus-on-dark");
    // La opción elegida de la barra es blanca: el foco suma un borde interior índigo.
    assertThat(block(css, ".sidebar .nav-item:selected:focused"))
        .contains("-fd-sidebar-selected-text");
    assertThat(general).isNotNegative();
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
