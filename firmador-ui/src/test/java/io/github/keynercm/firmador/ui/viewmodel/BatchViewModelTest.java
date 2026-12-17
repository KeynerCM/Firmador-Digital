package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.RelativeStampPosition.Anchor;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.TokenException;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.BatchViewModel.Entry;
import io.github.keynercm.firmador.ui.viewmodel.BatchViewModel.EntryState;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class BatchViewModelTest {

  private static final Path A = Path.of("lote", "a.pdf");
  private static final Path B = Path.of("lote", "b.pdf");

  private final FakeUi fake = new FakeUi();
  private final SignViewModel sign = new SignViewModel(fake.services(), UiExecutor.direct());
  private final BatchViewModel batch =
      new BatchViewModel(fake.services(), UiExecutor.direct(), sign);

  private void readyToSign() {
    sign.readCard();
    batch.addFiles(List.of(A, B));
  }

  private List<EntryState> states() {
    return batch.entries().stream().map(entry -> entry.stateProperty().get()).toList();
  }

  @Test
  void needsDocumentsAndACertificate() {
    assertThat(batch.canStartBinding().get()).isFalse();
    batch.addFiles(List.of(A));
    assertThat(batch.canStartBinding().get()).isFalse();

    sign.readCard();

    assertThat(batch.canStartBinding().get()).isTrue();
  }

  @Test
  void ignoresFilesThatAreNotPdfOrAreRepeated() {
    batch.addFiles(List.of(A, Path.of("nota.txt"), A, B));

    assertThat(batch.entries()).extracting(Entry::path).containsExactly(A, B);
    assertThat(batch.statusProperty().get().message()).contains("Se omitieron 2 archivos");

    batch.remove(batch.entries().getFirst());
    assertThat(batch.entries()).extracting(Entry::path).containsExactly(B);
    batch.clear();
    assertThat(batch.entries()).isEmpty();
  }

  @Test
  void signsEveryDocumentWithTheStampOnTheLastPage() {
    readyToSign();

    batch.start();

    assertThat(states()).containsExactly(EntryState.SIGNED, EntryState.SIGNED);
    assertThat(fake.written)
        .containsOnlyKeys(Path.of("lote", "a-firmado.pdf"), Path.of("lote", "b-firmado.pdf"));
    assertThat(fake.stampPlacements).extracting(StampPlacement::page).containsExactly(2, 2);
    assertThat(fake.stampPlacements.getFirst().x()).isGreaterThan(FakeUi.LETTER.width() / 2);
    assertThat(batch.entries().getFirst().detailProperty().get()).isEqualTo("a-firmado.pdf");
    assertThat(batch.doneProperty().get()).isEqualTo(2);
    assertThat(batch.outputFolderProperty().get()).isEqualTo(Path.of("lote"));
    assertThat(batch.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    assertThat(batch.busyProperty().get()).isFalse();
    assertThat(fake.history)
        .extracting(io.github.keynercm.firmador.domain.SigningRecord::documentName)
        .containsExactly("b.pdf", "a.pdf");
  }

  @Test
  void firstPageTopLeftAndInvisibleOptions() {
    readyToSign();
    batch.lastPageProperty().set(false);
    batch.anchorProperty().set(Anchor.TOP_LEFT);

    batch.start();

    assertThat(fake.stampPlacements).extracting(StampPlacement::page).containsExactly(1, 1);
    assertThat(fake.stampPlacements.getFirst().y()).isLessThan(FakeUi.LETTER.height() / 2);

    fake.stampPlacements.clear();
    fake.written.clear();
    batch.visibleStampProperty().set(false);
    batch.start();
    assertThat(fake.stampPlacements).isEmpty();
    assertThat(fake.signRequests).last().satisfies(r -> assertThat(r.stamp()).isEmpty());
  }

  @Test
  void aFailedDocumentDoesNotStopTheOthers() {
    fake.failingDocuments.put("a.pdf", new SigningException("Sin sello de tiempo"));
    readyToSign();

    batch.start();

    assertThat(states()).containsExactly(EntryState.FAILED, EntryState.SIGNED);
    assertThat(batch.entries().getFirst().detailProperty().get()).isEqualTo("Sin sello de tiempo");
    assertThat(batch.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(batch.statusProperty().get().message()).startsWith("1 de 2 documentos firmados");
  }

  @Test
  void aCardErrorStopsTheBatch() {
    fake.failingDocuments.put(
        "a.pdf", new TokenException("La tarjeta no pudo firmar.", new IllegalStateException()));
    readyToSign();

    batch.start();

    assertThat(states()).containsExactly(EntryState.FAILED, EntryState.FAILED);
    assertThat(batch.entries().get(1).detailProperty().get()).contains("el lote se detuvo");
    assertThat(fake.written).isEmpty();
    // Auditoría v2 (V2-M8): las llaves leídas ya no sirven; hay que volver a leer la tarjeta.
    assertThat(sign.keys()).isEmpty();
    assertThat(sign.selectedKeyProperty().get()).isNull();
    assertThat(batch.canStartBinding().get()).isFalse();
  }

  @Test
  void cancellingStopsAfterTheCurrentDocument() {
    readyToSign();
    batch
        .entries()
        .getFirst()
        .stateProperty()
        .addListener((observable, previous, next) -> {
          if (next == EntryState.SIGNED) {
            batch.cancel();
          }
        });

    batch.start();

    assertThat(states()).containsExactly(EntryState.SIGNED, EntryState.PENDING);
    assertThat(batch.entries().get(1).detailProperty().get()).contains("se canceló");
    assertThat(batch.statusProperty().get().message()).contains("El lote se canceló");
  }

  @Test
  void aCardThatCannotBeOpenedLeavesEverythingPending() {
    readyToSign();
    fake.keysOnCard.clear();

    batch.start();

    assertThat(states()).containsExactly(EntryState.PENDING, EntryState.PENDING);
    assertThat(batch.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(batch.busyProperty().get()).isFalse();
  }

  @Test
  void signedDocumentsCanGoToAChosenFolder() {
    readyToSign();
    Path folder = Path.of("firmados");
    batch.destinationProperty().set(folder);

    batch.start();

    assertThat(fake.written)
        .containsOnlyKeys(folder.resolve("a-firmado.pdf"), folder.resolve("b-firmado.pdf"));
    assertThat(batch.outputFolderProperty().get()).isEqualTo(folder);
  }
}
