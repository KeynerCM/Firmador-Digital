package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TrailingDataTest {

  private static boolean present(String content) {
    return TrailingData.present(content.getBytes(StandardCharsets.ISO_8859_1));
  }

  @Test
  void aFileThatEndsAtItsLastEofHasNoTrailingData() {
    assertThat(present("%PDF-1.7\n...\n%%EOF")).isFalse();
    assertThat(present("%PDF-1.7\n...\n%%EOF\r\n")).isFalse();
    assertThat(present("%PDF-1.7\n...\n%%EOF\n \t\f\0")).isFalse();
  }

  @Test
  void anIncrementalUpdateEndingInEofHasNoTrailingData() {
    assertThat(present("%PDF-1.7\n%%EOF\n4 0 obj\n<< >>\nendobj\nxref\nstartxref\n9\n%%EOF\n"))
        .isFalse();
  }

  @Test
  void objectsAppendedAfterTheLastEofAreTrailingData() {
    assertThat(present("%PDF-1.7\n%%EOF\n4 0 obj\n<< >>\nendobj\n")).isTrue();
    assertThat(present("%PDF-1.7\n%%EOFx")).isTrue();
  }

  @Test
  void withoutAnyEofThereIsNothingToCompare() {
    assertThat(present("%PDF-1.7\n1 0 obj")).isFalse();
    assertThat(present("")).isFalse();
  }
}
