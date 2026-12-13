package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SigningRecordTest {

  private static final Instant NOW = Instant.parse("2026-12-12T15:00:00Z");
  private static final String HASH = "a".repeat(64);

  private static SigningRecord record(String name, String hash) {
    return new SigningRecord(
        NOW, name, "C:\\docs\\" + name, "C:\\docs\\firmado.pdf", hash, "ANA PÉREZ");
  }

  @Test
  void acceptsAValidRecord() {
    assertThatCode(() -> record("Contrato de alquiler.pdf", HASH)).doesNotThrowAnyException();
  }

  @Test
  void rejectsHashesThatAreNotLowercaseSha256() {
    assertThatThrownBy(() -> record("a.pdf", "A".repeat(64)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> record("a.pdf", "a".repeat(63)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> record("a.pdf", "g".repeat(64)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsControlCharactersThatCouldFakeEntries() {
    assertThatThrownBy(() -> record("a.pdf\nFIRMADO POR OTRO", HASH))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsBlankOrOversizedTexts() {
    assertThatThrownBy(() -> record(" ", HASH)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> record("a".repeat(SigningRecord.MAX_NAME_LENGTH + 1), HASH))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
