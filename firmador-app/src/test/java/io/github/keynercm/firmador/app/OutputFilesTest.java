package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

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

  @Test
  void suffixesAndFreeNamesNeverReplaceFiles() throws IOException {
    Path input = dir.resolve("Acta.pdf");
    assertThat(OutputFiles.withSuffix(input, OutputFiles.LONG_TERM_SUFFIX))
        .isEqualTo(dir.resolve("Acta-lta.pdf"));
    Path wanted = dir.resolve("Acta-firmado.pdf");
    assertThat(OutputFiles.freePath(wanted)).isEqualTo(wanted);

    Files.writeString(wanted, "x");
    Files.writeString(dir.resolve("Acta-firmado (2).pdf"), "x");

    assertThat(OutputFiles.freePath(wanted)).isEqualTo(dir.resolve("Acta-firmado (3).pdf"));
  }

  @Test
  void batchFoldersSkipPreviousResultsAndOtherFiles() throws IOException {
    Files.writeString(dir.resolve("b.pdf"), "x");
    Files.writeString(dir.resolve("a.PDF"), "x");
    Files.writeString(dir.resolve("a-firmado.pdf"), "x");
    Files.writeString(dir.resolve("a-firmado (2).pdf"), "x");
    Files.writeString(dir.resolve("notas.txt"), "x");

    assertThat(BatchCommand.expand(java.util.List.of(dir)))
        .containsExactly(dir.resolve("a.PDF"), dir.resolve("b.pdf"));
  }

  @Test
  void presetPositionsKeepAMarginOnLetterPages() {
    double free = 612 - 200;

    assertThat(BatchCommand.ratio(BatchCommand.Edge.END, free) * free).isCloseTo(376, within(1e-9));
    assertThat(BatchCommand.ratio(BatchCommand.Edge.START, free) * free)
        .isCloseTo(36, within(1e-9));
    assertThat(BatchCommand.ratio(BatchCommand.Edge.MIDDLE, free)).isEqualTo(0.5);
    assertThat(BatchCommand.ratio(BatchCommand.Edge.END, 50)).isEqualTo(1);
  }
}
