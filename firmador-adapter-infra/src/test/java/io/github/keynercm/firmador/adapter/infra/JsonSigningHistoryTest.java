package io.github.keynercm.firmador.adapter.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.SigningHistory;
import io.github.keynercm.firmador.domain.SigningRecord;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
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

  @Test
  void damagedFilesDamagedTwiceInTheSameSecondKeepBothCopiesUpToALimit() throws IOException {
    // Auditoría v2 (V2-M5): dos respaldos en el mismo segundo chocaban y se acumulaban sin límite.
    Files.createDirectories(dir.resolve("datos"));
    JsonSigningHistory history = new JsonSigningHistory(file());
    for (int i = 0; i < JsonSigningHistory.MAX_BACKUPS + 2; i++) {
      Files.writeString(file(), "{ dañado " + i, StandardCharsets.UTF_8);
      history.add(record(i));
    }

    assertThat(backups()).hasSize(JsonSigningHistory.MAX_BACKUPS);
  }

  @Test
  void removingFromADamagedFileLeavesItInPlace() throws IOException {
    Files.createDirectories(dir.resolve("datos"));
    Files.writeString(file(), "{ no es json", StandardCharsets.UTF_8);
    JsonSigningHistory history = new JsonSigningHistory(file());

    history.remove(record(1));

    assertThat(Files.readString(file())).isEqualTo("{ no es json");
    assertThat(backups()).isEmpty();
  }

  @Test
  void twoInstancesOnTheSameFileDoNotCollide()
      throws IOException, InterruptedException, ExecutionException {
    JsonSigningHistory first = new JsonSigningHistory(file());
    JsonSigningHistory second = new JsonSigningHistory(file());
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      List<Future<?>> tasks = new ArrayList<>();
      for (int i = 0; i < 20; i++) {
        int number = i;
        JsonSigningHistory history = i % 2 == 0 ? first : second;
        tasks.add(
            pool.submit(() -> {
              history.add(record(number));
              return history.entries();
            }));
      }
      for (Future<?> task : tasks) {
        task.get();
      }
    }

    assertThat(first.entries()).hasSize(20);
  }

  @Test
  void aVersionThatIsNotAWholeNumberOrADuplicateKeyIsDamaged() throws IOException {
    Files.createDirectories(dir.resolve("datos"));
    JsonSigningHistory history = new JsonSigningHistory(file());
    for (String content :
        new String[] {
          "{\"formato\":\"firmador-historial\",\"version\":\"1\",\"firmas\":[]}",
          "{\"formato\":\"firmador-historial\",\"version\":1.9,\"firmas\":[]}",
          "{\"formato\":\"firmador-historial\",\"version\":1,\"firmas\":[],\"firmas\":[]}"
        }) {
      Files.writeString(file(), content, StandardCharsets.UTF_8);
      history.add(record(1));
    }

    assertThat(backups()).hasSize(3);
  }

  @Test
  void manyDamagedEntriesStopTheReadingEarly() throws IOException {
    Files.createDirectories(dir.resolve("datos"));
    String broken = "{\"documento\":1},".repeat(200_000);
    Files.writeString(
        file(),
        "{\"formato\":\"firmador-historial\",\"version\":1,\"firmas\":[" + broken + "{}]}",
        StandardCharsets.UTF_8);

    assertThat(new JsonSigningHistory(file()).entries()).isEmpty();
  }

  private List<Path> backups() throws IOException {
    try (Stream<Path> files = Files.list(dir.resolve("datos"))) {
      return files.filter(path -> String.valueOf(path.getFileName()).contains(".danado-")).toList();
    }
  }

  /**
   * En Windows, un programa que abre el archivo sin permitir borrarlo (como el antivirus al revisar
   * un archivo recién escrito) impide reemplazarlo por un momento: el guardado espera y reintenta.
   */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void savingWaitsForAProgramThatHoldsTheFileForAMoment() throws IOException, InterruptedException {
    JsonSigningHistory history = new JsonSigningHistory(file());
    history.add(record(1));
    CountDownLatch opened = new CountDownLatch(1);
    Thread release = Thread.ofVirtual().start(() -> holdFor300Millis(file().toFile(), opened));
    opened.await();

    history.add(record(2));
    release.join();

    assertThat(history.entries()).hasSize(2);
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aFileHeldForTooLongStillFailsWithItsError() throws IOException {
    JsonSigningHistory history = new JsonSigningHistory(file());
    history.add(record(1));

    try (FileInputStream held = new FileInputStream(file().toFile())) {
      assertThat(held.available()).isPositive();
      assertThatThrownBy(() -> history.add(record(2))).isInstanceOf(FileSystemException.class);
    }
    assertThat(history.entries()).hasSize(1);
  }

  /** Abre el archivo como lo haría un antivirus, avisa y lo suelta a los 300 ms. */
  @Test
  void aBusyFileIsTriedAgainUntilItIsFree() throws IOException {
    AtomicInteger calls = new AtomicInteger();
    JsonSigningHistory.retryingWhileBusy(() -> {
      int call = calls.incrementAndGet();
      if (call == 1) {
        throw new AccessDeniedException("historial.json");
      }
      if (call == 2) {
        throw new FileSystemException("historial.json", null, "en uso por otro proceso");
      }
    });
    assertThat(calls).hasValue(3);
  }

  @Test
  void otherFileErrorsAreNotTriedAgain() {
    AtomicInteger calls = new AtomicInteger();
    assertThatThrownBy(() ->
            JsonSigningHistory.retryingWhileBusy(() -> {
              calls.incrementAndGet();
              throw new NoSuchFileException("historial.json");
            }))
        .isInstanceOf(NoSuchFileException.class);
    assertThat(calls).hasValue(1);
  }

  @Test
  void aFileBusyForTooLongFailsWithItsErrorAfterTheLastAttempt() {
    AtomicInteger calls = new AtomicInteger();
    assertThatThrownBy(() ->
            JsonSigningHistory.retryingWhileBusy(() -> {
              calls.incrementAndGet();
              throw new AccessDeniedException("historial.json");
            }))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(calls).hasValue(JsonSigningHistory.REPLACE_ATTEMPTS);
  }

  @Test
  void anInterruptionStopsTheWaitAndKeepsTheThreadInterrupted() {
    Thread.currentThread().interrupt();
    try {
      assertThatThrownBy(() ->
              JsonSigningHistory.retryingWhileBusy(() -> {
                throw new AccessDeniedException("historial.json");
              }))
          .isInstanceOf(InterruptedIOException.class)
          .hasCauseInstanceOf(AccessDeniedException.class);
      assertThat(Thread.currentThread().isInterrupted()).isTrue();
    } finally {
      assertThat(Thread.interrupted()).isTrue();
    }
  }

  private static void holdFor300Millis(java.io.File file, CountDownLatch opened) {
    try (FileInputStream held = new FileInputStream(file)) {
      opened.countDown();
      Thread.sleep(300);
      held.getChannel().force(false);
    } catch (IOException | InterruptedException e) {
      opened.countDown();
      Thread.currentThread().interrupt();
    }
  }
}
