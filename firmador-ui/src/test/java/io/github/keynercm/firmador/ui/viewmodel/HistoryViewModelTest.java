package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.SigningRecord;
import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel.FileState;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel.Row;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HistoryViewModelTest {

  private final FakeUi fake = new FakeUi();
  private final HistoryViewModel model = new HistoryViewModel(fake.services(), UiExecutor.direct());

  /** Firma anotada cuyo archivo, en el doble de prueba, tiene el contenido {@code pdf(nombre)}. */
  private static SigningRecord record(String signedName, String hashOf, String signer) {
    Path signed = Path.of("firmados", signedName).toAbsolutePath();
    return new SigningRecord(
        FakeUi.NOW,
        signedName.replace("-firmado", ""),
        signed.resolveSibling(signedName.replace("-firmado", "")).toString(),
        signed.toString(),
        FakeUi.pdf(hashOf).sha256(),
        signer);
  }

  private static FileState state(Row row) {
    return row.stateProperty().get();
  }

  @Test
  void showsAnEmptyHistory() {
    model.refresh();

    assertThat(model.rows()).isEmpty();
    assertThat(model.summaryBinding().get()).isEqualTo("Todavía no hay firmas anotadas.");
    assertThat(model.enabledProperty().get()).isTrue();
  }

  @Test
  void tellsWhetherEachSignedFileIsUnchangedChangedOrMissing() {
    SigningRecord intact = record("acta-firmado.pdf", "acta-firmado.pdf", "Ana Pérez");
    SigningRecord changed = record("contrato-firmado.pdf", "otra cosa", "Ana Pérez");
    SigningRecord missing = record("viejo-firmado.pdf", "viejo-firmado.pdf", "Ana Pérez");
    fake.history.addAll(java.util.List.of(intact, changed, missing));
    fake.missingFiles.add(Path.of(missing.signedPath()));

    model.refresh();

    assertThat(model.rows())
        .extracting(HistoryViewModelTest::state)
        .containsExactly(FileState.INTACT, FileState.CHANGED, FileState.MISSING);
    assertThat(model.summaryBinding().get()).isEqualTo("3 firmas");
  }

  @Test
  void searchesByNameSignerOrFolderIgnoringCase() {
    fake.history.add(record("acta-firmado.pdf", "x", "Ana Pérez"));
    fake.history.add(record("Contrato-firmado.pdf", "x", "Luis Mora"));
    model.refresh();

    model.searchProperty().set("contrato");
    assertThat(model.rows()).extracting(row -> row.record().signer()).containsExactly("Luis Mora");
    assertThat(model.summaryBinding().get()).isEqualTo("1 de 2 firmas");

    model.searchProperty().set("PÉREZ");
    assertThat(model.rows()).extracting(row -> row.record().signer()).containsExactly("Ana Pérez");

    model.searchProperty().set("");
    assertThat(model.rows()).hasSize(2);
  }

  @Test
  void theStartScreenShowsTheLastFiveSignaturesWhateverTheSearch() {
    for (int number = 1; number <= 7; number++) {
      fake.history.add(record("doc" + number + "-firmado.pdf", "x", "Ana Pérez"));
    }
    model.refresh();
    model.searchProperty().set("doc7");

    assertThat(model.recent())
        .extracting(row -> row.record().documentName())
        .containsExactly("doc1.pdf", "doc2.pdf", "doc3.pdf", "doc4.pdf", "doc5.pdf");
    assertThat(model.rows()).hasSize(1);

    model.clear();
    assertThat(model.recent()).isEmpty();
  }

  @Test
  void removingOrClearingNeverTouchesTheDocuments() {
    fake.history.add(record("a-firmado.pdf", "x", "Ana Pérez"));
    fake.history.add(record("b-firmado.pdf", "x", "Ana Pérez"));
    model.refresh();

    model.remove(model.rows().getFirst());
    assertThat(fake.history).hasSize(1);
    assertThat(model.rows()).hasSize(1);

    model.clear();
    assertThat(fake.history).isEmpty();
    assertThat(model.rows()).isEmpty();
    assertThat(fake.written).isEmpty();
    assertThat(model.statusProperty().get().message()).contains("no se tocaron");
  }

  @Test
  void reportsWhenTheHistoryIsTurnedOffOrUnreadable() {
    fake.settings =
        new Settings(
            Optional.empty(), "-firmado", Settings.SINPE_TSA, Settings.Theme.SYSTEM, false);
    model.refresh();
    assertThat(model.enabledProperty().get()).isFalse();

    fake.historyFailure = new IOException("Acceso denegado");
    model.refresh();
    assertThat(model.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(model.busyProperty().get()).isFalse();
  }
}
