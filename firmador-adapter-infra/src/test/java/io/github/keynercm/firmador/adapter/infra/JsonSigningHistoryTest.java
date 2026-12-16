package io.github.keynercm.firmador.adapter.infra;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.SigningHistory;
import io.github.keynercm.firmador.domain.SigningRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonSigningHistoryTest {

  private static final Instant NOW = Instant.parse("2026-12-12T15:00:00Z");

  @TempDir Path dir;

  private Path file() {
    return dir.resolve("datos").resolve("historial.json");
  }

  private static SigningRecord record(int number) {
    return new SigningRecord(
        NOW.plusSeconds(number),
        "Documento " + number + ".pdf",
        "C:\\docs\\Documento " + number + ".pdf",
        "C:\\docs\\Documento " + number + "-firmado.pdf",
        String.format("%064x", number),
        "ANA PÉREZ");
  }

  @Test
  void startsEmptyAndKeepsTheNewestFirst() throws IOException {
    JsonSigningHistory history = new JsonSigningHistory(file());
    assertThat(history.entries()).isEmpty();

    history.add(record(1));
    history.add(record(2));

    assertThat(new JsonSigningHistory(file()).entries()).containsExactly(record(2), record(1));
  }

  @Test
  void neverStoresTheDocumentOnlyItsNameAndHash() throws IOException {
    new JsonSigningHistory(file()).add(record(1));

    String json = Files.readString(file(), StandardCharsets.UTF_8);
    assertThat(json)
        .contains("\"formato\"", "firmador-historial", "\"sha256\"", "Documento 1.pdf")
        .doesNotContain("%PDF");
  }

  @Test
  void removesOneEntryAndClearsEverything() throws IOException {
    JsonSigningHistory history = new JsonSigningHistory(file());
    history.add(record(1));
    history.add(record(2));

    history.remove(record(1));
    assertThat(history.entries()).containsExactly(record(2));

    history.clear();
    assertThat(history.entries()).isEmpty();
    assertThat(file()).doesNotExist();
  }

  @Test
  void dropsTheOldestEntriesPastTheLimit() throws IOException {
    JsonSigningHistory history = new JsonSigningHistory(file());
    for (int number = 0; number <= SigningHistory.MAX_ENTRIES; number++) {
      history.add(record(number));
    }

    assertThat(history.entries())
        .hasSize(SigningHistory.MAX_ENTRIES)
        .first()
        .isEqualTo(record(SigningHistory.MAX_ENTRIES));
    assertThat(history.entries()).doesNotContain(record(0));
  }

  @Test
  void skipsDamagedEntriesAndIgnoresADamagedFile() throws IOException {
    Files.createDirectories(dir.resolve("datos"));
    Files.writeString(
        file(),
        """
        {"formato": "firmador-historial", "version": 1, "firmas": [
          {"firmadoEl": "2026-12-12T15:00:01Z", "documento": "Bueno.pdf",
           "original": "C:\\\\docs\\\\Bueno.pdf", "firmado": "C:\\\\docs\\\\Bueno-firmado.pdf",
           "sha256": "HASH_B", "firmante": "ANA PÉREZ"},
          {"firmadoEl": "ayer", "documento": "Malo.pdf"},
          {"firmadoEl": "2026-12-12T15:00:02Z", "documento": "Con\\nsalto.pdf",
           "original": "x", "firmado": "y", "sha256": "HASH_C", "firmante": "Z"}
        ]}
        """
            .replace("HASH_B", "b".repeat(64))
            .replace("HASH_C", "c".repeat(64)),
        StandardCharsets.UTF_8);

    assertThat(new JsonSigningHistory(file()).entries())
        .extracting(SigningRecord::documentName)
        .containsExactly("Bueno.pdf");

    Files.writeString(file(), "{ no es json", StandardCharsets.UTF_8);
    assertThat(new JsonSigningHistory(file()).entries()).isEmpty();

    Files.writeString(file(), "{\"formato\": \"otro\", \"version\": 1}", StandardCharsets.UTF_8);
    assertThat(new JsonSigningHistory(file()).entries()).isEmpty();
  }

  @Test
  void neverWritesMoreThanTheLimitAndKeepsTheNewest() throws IOException {
    JsonSigningHistory history = new JsonSigningHistory(file());
    String longFolder = "C:\\" + "carpeta-muy-larga\\".repeat(200);
    for (int number = 0; number < SigningHistory.MAX_ENTRIES; number++) {
      history.add(
          new SigningRecord(
              NOW.plusSeconds(number),
              "Documento " + number + ".pdf",
              longFolder + "Documento " + number + ".pdf",
              longFolder + "Documento " + number + "-firmado.pdf",
              String.format("%064x", number),
              "ANA PÉREZ"));
    }

    assertThat(Files.size(file())).isLessThanOrEqualTo(JsonSigningHistory.MAX_BYTES);
    List<SigningRecord> entries = history.entries();
    assertThat(entries).isNotEmpty().hasSizeLessThan(SigningHistory.MAX_ENTRIES);
    assertThat(entries.getFirst().documentName())
        .isEqualTo("Documento " + (SigningHistory.MAX_ENTRIES - 1) + ".pdf");
  }

  @Test
  void keepsADamagedFileAsideInsteadOfReplacingIt() throws IOException {
    Files.createDirectories(dir.resolve("datos"));
    Files.writeString(file(), "{ no es json", StandardCharsets.UTF_8);
    JsonSigningHistory history = new JsonSigningHistory(file());

    history.add(record(1));

    assertThat(history.entries()).containsExactly(record(1));
    List<Path> backups = backups();
    assertThat(backups).hasSize(1);
    assertThat(Files.readString(backups.getFirst())).isEqualTo("{ no es json");
  }

  @Test
  void keepsAnOversizedFileAsideToo() throws IOException {
    Files.createDirectories(dir.resolve("datos"));
    Files.write(file(), new byte[(int) JsonSigningHistory.MAX_BYTES + 1]);
    JsonSigningHistory history = new JsonSigningHistory(file());

    assertThat(history.entries()).isEmpty();
    history.add(record(1));

    assertThat(history.entries()).containsExactly(record(1));
    assertThat(backups()).hasSize(1);
  }

  private List<Path> backups() throws IOException {
    try (Stream<Path> files = Files.list(dir.resolve("datos"))) {
      return files.filter(path -> String.valueOf(path.getFileName()).contains(".danado-")).toList();
    }
  }
}
