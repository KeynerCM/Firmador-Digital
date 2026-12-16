package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** El firmado nunca puede reemplazar al original, aunque se lo nombre por otra ruta. */
class SameFileTest {

  @TempDir Path dir;

  @Test
  void theSamePathWrittenDifferentlyIsTheSameFile() {
    assertThat(SignViewModel.sameFile(dir.resolve("a.pdf"), dir.resolve("x/../a.pdf"))).isTrue();
    assertThat(SignViewModel.sameFile(dir.resolve("a.pdf"), dir.resolve("b.pdf"))).isFalse();
    assertThat(SignViewModel.sameFile(null, dir.resolve("b.pdf"))).isFalse();
  }

  @Test
  void aHardLinkToTheOriginalIsTheSameFile() throws IOException {
    Path original = Files.writeString(dir.resolve("contrato.pdf"), "%PDF-1.7");
    Path link = Files.createLink(dir.resolve("otro-nombre.pdf"), original);

    assertThat(SignViewModel.sameFile(link, original)).isTrue();
  }
}
