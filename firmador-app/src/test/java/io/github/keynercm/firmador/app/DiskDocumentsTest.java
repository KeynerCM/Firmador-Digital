package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.ui.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiskDocumentsTest {

  @TempDir Path dir;

  private final DesktopAdapters.DiskDocuments files =
      new DesktopAdapters.DiskDocuments(Settings::defaults);

  @Test
  void theStreamedDigestIsTheSameAsTheDocumentOne() throws IOException {
    PdfDocument document = TestDocuments.blankPdf("a.pdf");
    Path path = Files.write(dir.resolve("a.pdf"), document.content());

    assertThat(files.sha256(path)).isEqualTo(document.sha256());
  }

  @Test
  void onlyRegularFilesAreRead() {
    // Auditoría v2 (V2-M8): una tubería o un dispositivo bloquearían la lectura.
    assertThatThrownBy(() -> files.sha256(dir)).isInstanceOf(NoSuchFileException.class);
  }

  @Test
  void aMissingFileIsReportedAsMissing() {
    assertThatThrownBy(() -> files.sha256(dir.resolve("no-existe.pdf")))
        .isInstanceOf(NoSuchFileException.class);
  }
}
