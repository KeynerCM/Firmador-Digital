package io.github.keynercm.firmador.adapter.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampTemplate;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StampTemplateJsonTest {

  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

  private static StampTemplate sample() {
    return new StampTemplate(
        "Vicepresidencia",
        240,
        110,
        List.of(
            new StampElement.Image(new StampBox(4, 30, 90, 50), PNG),
            new StampElement.Rule(new StampBox(100, 5, 1.5, 100), "#2E75B6"),
            new StampElement.Text(
                new StampBox(108, 64, 130, 14), "{nombre}", 8.5, true, "#333333")));
  }

  private static byte[] json(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static String minimal(String extraRoot, String element) {
    return "{\"formato\":\"firmador-sello\",\"version\":1,\"nombre\":\"X\",\"ancho\":100,\"alto\":50,"
        + extraRoot
        + "\"elementos\":["
        + element
        + "]}";
  }

  private static final String RULE =
      "{\"tipo\":\"linea\",\"x\":0,\"y\":0,\"ancho\":10,\"alto\":10,\"color\":\"#000000\"}";

  @Test
  void writesAndReadsBackTheSameTemplate() {
    StampTemplate template = sample();

    StampTemplate read = StampTemplateJson.read(StampTemplateJson.write(template));

    assertThat(read).isEqualTo(template);
    assertThat(new String(StampTemplateJson.write(template), StandardCharsets.UTF_8))
        .contains("\"formato\" : \"firmador-sello\"")
        .contains("\"version\" : 1");
  }

  @Test
  void bundledDefaultTemplateIsValid() {
    StampTemplate template = StampTemplateJson.defaultTemplate();

    assertThat(template.name()).isEqualTo("Predeterminado");
    assertThat(template.elements()).hasSize(5);
  }

  @Test
  void readsAMinimalTemplate() {
    assertThat(StampTemplateJson.read(json(minimal("", RULE))).elements()).hasSize(1);
  }

  @Test
  void rejectsOtherFormatsAndVersions() {
    assertThatThrownBy(
            () -> StampTemplateJson.read(json(minimal("", RULE).replace("firmador-sello", "otro"))))
        .hasMessageContaining("no es una plantilla de sello");
    assertThatThrownBy(() ->
            StampTemplateJson.read(
                json(minimal("", RULE).replace("\"version\":1", "\"version\":2"))))
        .hasMessageContaining("Versión de plantilla no admitida");
  }

  @Test
  void rejectsUnknownFieldsAtEveryLevel() {
    assertThatThrownBy(() -> StampTemplateJson.read(json(minimal("\"extra\":1,", RULE))))
        .hasMessageContaining("Campo desconocido")
        .hasMessageContaining("extra");
    assertThatThrownBy(() ->
            StampTemplateJson.read(json(minimal("", RULE.replace("}", ",\"@class\":\"x\"}")))))
        .hasMessageContaining("Campo desconocido");
  }

  @Test
  void rejectsInvalidContent() {
    assertThatThrownBy(() ->
            StampTemplateJson.read(
                json(minimal("", "{\"tipo\":\"video\",\"x\":0,\"y\":0,\"ancho\":1,\"alto\":1}"))))
        .hasMessageContaining("Tipo de elemento desconocido");
    assertThatThrownBy(() ->
            StampTemplateJson.read(
                json(
                    minimal(
                        "",
                        "{\"tipo\":\"imagen\",\"x\":0,\"y\":0,\"ancho\":1,\"alto\":1,\"datos\":\"no*base64\"}"))))
        .hasMessageContaining("Base64");
    assertThatThrownBy(() ->
            StampTemplateJson.read(
                json(
                    minimal(
                        "",
                        "{\"tipo\":\"texto\",\"x\":0,\"y\":0,\"ancho\":10,\"alto\":10,\"texto\":\"{correo}\","
                            + "\"tamano\":8,\"negrita\":false,\"color\":\"#000000\"}"))))
        .hasMessageContaining("{correo}");
    assertThatThrownBy(
            () -> StampTemplateJson.read(json(minimal("", RULE.replace("\"x\":0", "\"x\":\"0\"")))))
        .hasMessageContaining("debe ser un número");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{", "[]", "null", "{\"formato\":\"firmador-sello\"}"})
  void rejectsMalformedDocuments(String text) {
    assertThatThrownBy(() -> StampTemplateJson.read(json(text)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsDuplicateKeysAndVersionsThatAreNotWholeNumbers() {
    // Auditoría SEC-M11: cada lector de JSON podría quedarse con un valor distinto.
    assertThatThrownBy(() -> StampTemplateJson.read(json(minimal("\"nombre\":\"Y\",", RULE))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            StampTemplateJson.read(
                json(minimal("", RULE).replace("\"version\":1", "\"version\":\"1\""))))
        .hasMessageContaining("Versión de plantilla no admitida");
    assertThatThrownBy(() ->
            StampTemplateJson.read(
                json(minimal("", RULE).replace("\"version\":1", "\"version\":1.5"))))
        .hasMessageContaining("Versión de plantilla no admitida");
  }

  @Test
  void rejectsTooManyElementsBeforeDecodingThem() {
    String many = String.join(",", java.util.Collections.nCopies(21, RULE));

    assertThatThrownBy(() -> StampTemplateJson.read(json(minimal("", many))))
        .hasMessageContaining("más de 20 elementos");
  }

  @Test
  void rejectsFilesLargerThanTheLimit() {
    assertThatThrownBy(() -> StampTemplateJson.read(new byte[StampTemplateJson.MAX_BYTES + 1]))
        .hasMessageContaining("tamaño máximo");
  }
}
