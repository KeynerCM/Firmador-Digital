package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InputFilesTest {

  @TempDir Path dir;

  @Test
  void readsAFileUpToTheLimit() throws IOException {
    Path file = Files.write(dir.resolve("a.bin"), new byte[10]);

    assertThat(InputFiles.read(file, 10, "grande")).hasSize(10);
  }

  @Test
  void refusesAFileOverTheLimitWithoutReadingItAll() throws IOException {
    Path file = Files.write(dir.resolve("b.bin"), new byte[11]);

    assertThatThrownBy(() -> InputFiles.read(file, 10, "demasiado grande"))
        .isInstanceOf(IOException.class)
        .hasMessage("demasiado grande");
  }

  @Test
  void refusesFoldersAndMissingFiles() throws IOException {
    Path folder = Files.createDirectory(dir.resolve("carpeta.pdf"));

    assertThatThrownBy(() -> InputFiles.readPdf(folder)).isInstanceOf(NoSuchFileException.class);
    assertThatThrownBy(() -> InputFiles.readPdf(dir.resolve("no-existe.pdf")))
        .isInstanceOf(NoSuchFileException.class);
  }
}
