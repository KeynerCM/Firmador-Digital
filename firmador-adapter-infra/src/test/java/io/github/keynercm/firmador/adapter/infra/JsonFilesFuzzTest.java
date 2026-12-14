package io.github.keynercm.firmador.adapter.infra;

import static org.assertj.core.api.Assertions.assertThat;

import com.code_intelligence.jazzer.junit.FuzzTest;
import io.github.keynercm.firmador.domain.SigningHistory;
import io.github.keynercm.firmador.domain.StampTemplate;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Fuzzing (Jazzer) de los archivos JSON que la aplicación lee: plantillas de sello (que se importan
 * de otras personas) e historial de firmas (que puede dañarse en el disco).
 */
class JsonFilesFuzzTest {

  private static final Path HISTORY;

  static {
    try {
      HISTORY = Files.createTempFile("historial-fuzz", ".json");
      HISTORY.toFile().deleteOnExit();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Una plantilla se lee o se rechaza con {@link IllegalArgumentException}; lo que se lee se
   * escribe y se vuelve a leer igual.
   */
  @FuzzTest(maxDuration = "5m")
  void template(byte[] json) {
    StampTemplate template;
    try {
      template = StampTemplateJson.read(json);
    } catch (IllegalArgumentException rejected) {
      return;
    }
    assertThat(StampTemplateJson.read(StampTemplateJson.write(template))).isEqualTo(template);
  }

  /** Un historial dañado nunca falla: se leen las entradas sanas, hasta el máximo. */
  @FuzzTest(maxDuration = "5m")
  void history(byte[] content) throws IOException {
    Files.write(HISTORY, content);

    assertThat(new JsonSigningHistory(HISTORY).entries())
        .hasSizeLessThanOrEqualTo(SigningHistory.MAX_ENTRIES);
  }
}
