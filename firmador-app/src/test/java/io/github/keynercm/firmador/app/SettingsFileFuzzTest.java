package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.code_intelligence.jazzer.junit.FuzzTest;
import io.github.keynercm.firmador.ui.Settings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Fuzzing (Jazzer) de {@code ajustes.properties}: un archivo dañado o editado a mano nunca impide
 * abrir el programa; cada valor inválido vuelve al de fábrica.
 */
class SettingsFileFuzzTest {

  private static final Path FILE;

  static {
    try {
      FILE = Files.createTempFile("ajustes-fuzz", ".properties");
      FILE.toFile().deleteOnExit();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @FuzzTest(maxDuration = "5m")
  void read(byte[] content) throws IOException {
    Files.write(FILE, content);

    Settings settings = SettingsFile.read(FILE);

    assertThat(Settings.suffixProblem(settings.signedSuffix())).isEmpty();
    assertThat(Settings.timestampAuthorityProblem(settings.timestampAuthority().toString()))
        .isEmpty();
    settings.outputFolder().ifPresent(folder -> assertThat(folder).isAbsolute());
  }
}
