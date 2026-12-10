package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OutputFilesTest {

  @TempDir Path dir;

  @Test
  void defaultOutputAddsSuffixNextToTheInput() {
    assertThat(OutputFiles.defaultOutput(dir.resolve("Constancia.PDF")))
        .isEqualTo(dir.resolve("Constancia-firmado.pdf"));
    assertThat(OutputFiles.defaultOutput(dir.resolve("sin-extension")))
        .isEqualTo(dir.resolve("sin-extension-firmado.pdf"));
  }

  @Test
  void writesTheContentAndLeavesNoTemporaryFiles() throws IOException {
    Path target = dir.resolve("salida.pdf");

    OutputFiles.writeAtomically(target, bytes("nuevo"), false);

    assertThat(target).hasContent("nuevo");
    try (var files = Files.list(dir)) {
      assertThat(files).containsExactly(target);
    }
  }

  @Test
  void refusesToOverwriteUnlessAllowed() throws IOException {
    Path target = Files.writeString(dir.resolve("salida.pdf"), "original");

    assertThatThrownBy(() -> OutputFiles.writeAtomically(target, bytes("nuevo"), false))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("--sobrescribir");
    assertThat(target).hasContent("original");

    OutputFiles.writeAtomically(target, bytes("nuevo"), true);
    assertThat(target).hasContent("nuevo");
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }
}
