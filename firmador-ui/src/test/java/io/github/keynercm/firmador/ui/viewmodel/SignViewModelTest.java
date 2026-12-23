package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.ui.UiExecutor;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignViewModelTest {

  private FakeUi fake;
  private SignViewModel viewModel;

  @BeforeEach
  void setUp() {
    fake = new FakeUi();
    viewModel = new SignViewModel(fake.services(), UiExecutor.direct());
  }

  private void openAndReadCard() {
    viewModel.openDocument(FakeUi.INPUT);
    viewModel.readCard();
  }

  @Test
  void startsWithTheDefaultTemplateAndNothingToSign() {
    assertThat(viewModel.templateProperty().get().name()).isEqualTo("Predeterminado");
    assertThat(viewModel.canSignBinding().get()).isFalse();
    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.IDLE);
  }

  @Test
  void startsWithTheLastSavedTemplateTheUserChose() {
    fake.savedTemplates.put("Presidencia", FakeUi.template("Presidencia", 180, 60));
    fake.rememberedTemplate = "Presidencia";

    SignViewModel restored = new SignViewModel(fake.services(), UiExecutor.direct());

    assertThat(restored.templateProperty().get().name()).isEqualTo("Presidencia");
    assertThat(restored.stampWidthProperty().get()).isEqualTo(180);
  }

  @Test
  void fallsBackToTheDefaultWhenTheRememberedTemplateWasDeleted() {
    fake.rememberedTemplate = "Borrada";

    SignViewModel restored = new SignViewModel(fake.services(), UiExecutor.direct());

    assertThat(restored.templateProperty().get().name()).isEqualTo("Predeterminado");
  }

  @Test
  void remembersEachTemplateTheUserChooses() {
    viewModel.templateProperty().set(FakeUi.template("Acta", 200, 50));

    assertThat(fake.rememberedTemplate).isEqualTo("Acta");
  }

  @Test
  void openingADocumentPlacesTheStampAtTheBottomRightOfTheLastPage() {
    viewModel.openDocument(FakeUi.INPUT);

    assertThat(viewModel.pages()).hasSize(2);
    assertThat(viewModel.stampPageProperty().get()).isEqualTo(2);
    assertThat(viewModel.stampXProperty().get()).isCloseTo(612 - 220 - 36, within(0.001));
    assertThat(viewModel.stampYProperty().get()).isCloseTo(792 - 70 - 36, within(0.001));
    assertThat(viewModel.statusProperty().get().message()).contains("2 páginas");
  }

  @Test
  void theStampCannotLeaveThePage() {
    viewModel.openDocument(FakeUi.INPUT);

    viewModel.moveStamp(-50, 10_000);

    assertThat(viewModel.stampXProperty().get()).isZero();
    assertThat(viewModel.stampYProperty().get()).isCloseTo(792 - 70, within(0.001));
  }

  @Test
  void readingTheCardSelectsTheSigningKey() {
    openAndReadCard();

    assertThat(viewModel.keys()).hasSize(1);
    assertThat(viewModel.selectedKeyProperty().get().id()).isEqualTo("firma-1");
    assertThat(viewModel.canSignBinding().get()).isTrue();
    assertThat(viewModel.cardSummary().get()).isEqualTo("Ana Pérez");
  }

  @Test
  void aCardWithoutUsableKeysIsReported() {
    fake.keysOnCard.clear();

    viewModel.readCard();

    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(viewModel.busyProperty().get()).isFalse();
  }

  @Test
  void signingIsNotedInTheHistoryWithTheHashButNotTheDocument() {
    openAndReadCard();

    viewModel.sign();

    assertThat(fake.history).hasSize(1);
    io.github.keynercm.firmador.domain.SigningRecord record = fake.history.getFirst();
    assertThat(record.documentName()).isEqualTo("constancia.pdf");
    assertThat(record.signedPath())
        .isEqualTo(
            FakeUi.INPUT.resolveSibling("constancia-firmado.pdf").toAbsolutePath().toString());
    assertThat(record.sha256()).isEqualTo(FakeUi.pdf("firmado").sha256());
    assertThat(record.signer()).isEqualTo("Ana Pérez");
    assertThat(record.signedAt()).isEqualTo(FakeUi.NOW);
  }

  @Test
  void signingStillSucceedsWhenTheHistoryCannotBeWritten() {
    fake.historyFailure = new java.io.IOException("Disco lleno");
    openAndReadCard();

    viewModel.sign();

    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    assertThat(viewModel.statusProperty().get().message())
        .contains("No se pudo anotar en el historial");
  }

  @Test
  void nothingIsNotedWhenTheHistoryIsTurnedOff() {
    fake.settings =
        new io.github.keynercm.firmador.ui.Settings(
            java.util.Optional.empty(),
            "-firmado",
            io.github.keynercm.firmador.ui.Settings.SINPE_TSA,
            io.github.keynercm.firmador.ui.Settings.Theme.SYSTEM,
            false);
    openAndReadCard();

    viewModel.sign();

    assertThat(fake.history).isEmpty();
    assertThat(viewModel.statusProperty().get().message()).doesNotContain("historial");
  }

  @Test
  void signingWritesNextToTheOriginalWithTheVisibleStamp() {
    openAndReadCard();
    viewModel.positionProperty().set("Presidencia");
    viewModel.moveStamp(100, 200);

    viewModel.sign();

    Path expected = FakeUi.INPUT.resolveSibling("constancia-firmado.pdf");
    assertThat(fake.written).containsKey(expected);
    assertThat(viewModel.lastSignedProperty().get()).isEqualTo(expected);
    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    StampPlacement placement = fake.signRequests.getFirst().stamp().orElseThrow().placement();
    assertThat(placement.page()).isEqualTo(2);
    assertThat(placement.x()).isEqualTo(100);
    assertThat(placement.y()).isEqualTo(200);
    assertThat(fake.signRequests.getFirst().stamp().orElseThrow().position())
        .contains("Presidencia");
  }

  @Test
  void signingWithoutVisibleStampSendsNoStamp() {
    openAndReadCard();
    viewModel.visibleStampProperty().set(false);

    viewModel.sign();

    assertThat(fake.signRequests.getFirst().stamp()).isEmpty();
  }

  @Test
  void signingErrorsAreShownAndNothingIsWritten() {
    openAndReadCard();
    fake.signerFailure = new SigningException("No se pudo obtener el sello de tiempo.");

    viewModel.sign();

    assertThat(fake.written).isEmpty();
    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(viewModel.statusProperty().get().message())
        .isEqualTo("No se pudo obtener el sello de tiempo.");
    assertThat(viewModel.busyProperty().get()).isFalse();
  }

  @Test
  void aKeyRemovedFromTheCardIsNotUsed() {
    openAndReadCard();
    fake.keysOnCard.set(0, FakeUi.key("otra", "OTRA PERSONA (FIRMA)"));

    viewModel.sign();

    assertThat(fake.written).isEmpty();
    assertThat(viewModel.statusProperty().get().message()).contains("ya no está disponible");
  }

  @Test
  void aCardErrorClearsTheKeysSoSigningNeedsReadingTheCardAgain() {
    openAndReadCard();
    fake.failingDocuments.put(
        "constancia.pdf",
        new io.github.keynercm.firmador.domain.TokenException(
            "El PIN es incorrecto.", new IllegalStateException("CKR_PIN_INCORRECT")));

    viewModel.sign();

    assertThat(viewModel.keys()).isEmpty();
    assertThat(viewModel.selectedKeyProperty().get()).isNull();
    assertThat(viewModel.canSignBinding().get()).isFalse();
    assertThat(viewModel.statusProperty().get().message()).contains("PIN es incorrecto");
  }

  @Test
  void withTheWindowsStoreTheReadCardSignsWithoutReadingItAgain() {
    fake.reusableCard = true;
    openAndReadCard();

    viewModel.sign();
    assertThat(viewModel.statusProperty().get().message()).contains("Documento firmado");
    viewModel.sign();
    assertThat(viewModel.statusProperty().get().message()).contains("Documento firmado");

    assertThat(fake.written).isNotEmpty();
    assertThat(fake.cardOpens).isEqualTo(1);
    assertThat(fake.cardReads).isEqualTo(1);
    assertThat(fake.cardCloses).isZero();

    viewModel.releaseCard();
    viewModel.releaseCard();
    assertThat(fake.cardCloses).isEqualTo(1);
  }

  @Test
  void readingTheCardAgainClosesTheOneKeptOpen() {
    fake.reusableCard = true;
    openAndReadCard();

    viewModel.readCard();

    assertThat(fake.cardOpens).isEqualTo(2);
    assertThat(fake.cardCloses).isEqualTo(1);
  }

  @Test
  void aCardErrorAlsoClosesTheCardKeptOpen() {
    fake.reusableCard = true;
    openAndReadCard();
    fake.failingDocuments.put(
        "constancia.pdf",
        new io.github.keynercm.firmador.domain.TokenException(
            "La tarjeta no pudo firmar.", new IllegalStateException("retirada")));

    viewModel.sign();

    assertThat(fake.cardCloses).isEqualTo(1);
    assertThat(viewModel.keys()).isEmpty();
  }

  @Test
  void aCardThatCannotStayOpenIsOpenedAgainToSign() {
    openAndReadCard();

    viewModel.sign();

    assertThat(fake.written).hasSize(1);
    assertThat(fake.cardOpens).isEqualTo(2);
    assertThat(fake.cardCloses).isEqualTo(2);
  }

  @Test
  void aKeptKeyThatExpiredIsNotUsedWithoutReadingTheCard() {
    fake.reusableCard = true;
    openAndReadCard();
    fake.keysOnCard.set(0, FakeUi.key("otra", "OTRA PERSONA (FIRMA)"));
    viewModel.selectedKeyProperty().set(FakeUi.expiredKey("firma-1", "ANA PÉREZ (FIRMA)"));

    viewModel.sign();

    assertThat(fake.written).isEmpty();
    assertThat(viewModel.statusProperty().get().message()).contains("ya no está disponible");
  }

  @Test
  void changingTheTemplateResetsTheStampWidth() {
    viewModel.openDocument(FakeUi.INPUT);

    viewModel.templateProperty().set(FakeUi.template("Cargada", 100, 50));

    assertThat(viewModel.stampWidthProperty().get()).isEqualTo(100);
    assertThat(viewModel.stampHeight()).isEqualTo(50);
  }

  @Test
  void stampPreviewUsesTheCertificateName() {
    openAndReadCard();

    viewModel.renderStampPreview();

    assertThat(fake.renderedValues.getLast().holderName()).isEqualTo("Ana Pérez");
    assertThat(fake.renderedValues.getLast().holderId()).contains("1-0234-0567");
  }

  @Test
  void movingTheStampToAnotherPageKeepsItInside() {
    viewModel.openDocument(FakeUi.INPUT);

    viewModel.moveStampToPage(1);
    viewModel.moveStampToPage(9);

    assertThat(viewModel.stampPageProperty().get()).isEqualTo(1);
  }

  @Test
  void theStampCanBeDraggedToAnotherPage() {
    viewModel.openDocument(FakeUi.INPUT);

    viewModel.moveStampTo(1, 50, 60);

    assertThat(viewModel.stampPageProperty().get()).isEqualTo(1);
    assertThat(viewModel.stampXProperty().get()).isEqualTo(50);
    assertThat(viewModel.stampYProperty().get()).isEqualTo(60);
    viewModel.moveStampTo(7, 0, 0);
    assertThat(viewModel.stampPageProperty().get()).isEqualTo(1);
  }

  @Test
  void draggingTheStampSnapsItToTheGuidesUnlessTheToleranceIsZero() {
    viewModel.openDocument(FakeUi.INPUT);

    StampGuides snapped = viewModel.dragStampTo(1, 40, 300, 6);

    assertThat(viewModel.stampPageProperty().get()).isEqualTo(1);
    assertThat(viewModel.stampXProperty().get()).isEqualTo(36);
    assertThat(viewModel.stampYProperty().get()).isEqualTo(300);
    assertThat(snapped.vertical()).hasValue(36);
    assertThat(snapped.horizontal()).isEmpty();

    StampGuides free = viewModel.dragStampTo(1, 40, 300, 0);
    assertThat(viewModel.stampXProperty().get()).isEqualTo(40);
    assertThat(free.vertical()).isEmpty();
  }

  @Test
  void draggingPastTheEdgeKeepsTheStampOnThePageWithoutGuides() {
    viewModel.openDocument(FakeUi.INPUT);

    StampGuides guides = viewModel.dragStampTo(1, 600, 1000, 6);

    assertThat(viewModel.stampXProperty().get()).isEqualTo(612 - 220);
    assertThat(viewModel.stampYProperty().get()).isEqualTo(792 - 70);
    assertThat(guides.vertical()).isEmpty();
    assertThat(guides.horizontal()).isEmpty();
    StampGuides elsewhere = viewModel.dragStampTo(7, 36, 36, 6);
    assertThat(viewModel.stampPageProperty().get()).isEqualTo(1);
    assertThat(elsewhere.x()).isEqualTo(612 - 220);
  }

  @Test
  void doubleClickCentresTheStampOnThePoint() {
    viewModel.openDocument(FakeUi.INPUT);

    viewModel.placeStampCenteredAt(1, 306, 396);

    assertThat(viewModel.stampXProperty().get()).isCloseTo(306 - 110, within(0.001));
    assertThat(viewModel.stampYProperty().get()).isCloseTo(396 - 35, within(0.001));
  }

  @Test
  void quickPositionsUseTheDefaultMargin() {
    viewModel.openDocument(FakeUi.INPUT);

    viewModel.placeStamp(SignViewModel.StampCorner.TOP_RIGHT);
    assertThat(viewModel.stampXProperty().get()).isCloseTo(612 - 220 - 36, within(0.001));
    assertThat(viewModel.stampYProperty().get()).isCloseTo(36, within(0.001));

    viewModel.placeStamp(SignViewModel.StampCorner.BOTTOM_LEFT);
    assertThat(viewModel.stampXProperty().get()).isCloseTo(36, within(0.001));

    viewModel.placeStamp(SignViewModel.StampCorner.CENTER);
    assertThat(viewModel.stampXProperty().get()).isCloseTo((612 - 220) / 2.0, within(0.001));
    assertThat(viewModel.stampYProperty().get()).isCloseTo((792 - 70) / 2.0, within(0.001));
  }

  @Test
  void resizingKeepsTheStampReadableAndInsideThePage() {
    viewModel.openDocument(FakeUi.INPUT);

    viewModel.resizeStamp(10);
    assertThat(viewModel.stampWidthProperty().get()).isEqualTo(SignViewModel.MIN_STAMP_WIDTH);

    viewModel.resizeStamp(5_000);
    assertThat(viewModel.stampWidthProperty().get()).isEqualTo(600);
    assertThat(viewModel.stampXProperty().get() + viewModel.stampWidthProperty().get())
        .isLessThanOrEqualTo(612.0001);
  }

  @Test
  void closingTheDocumentKeepsTheCertificate() {
    openAndReadCard();

    viewModel.closeDocument();

    assertThat(viewModel.documentProperty().get()).isNull();
    assertThat(viewModel.pages()).isEmpty();
    assertThat(viewModel.selectedKeyProperty().get()).isNotNull();
    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.IDLE);
  }

  @Test
  void signingSavesWhereTheUserChose() {
    openAndReadCard();
    Path chosen = Path.of("Escritorio", "contrato final.pdf");

    assertThat(viewModel.suggestedSignedPath())
        .isEqualTo(FakeUi.INPUT.resolveSibling("constancia-firmado.pdf"));
    viewModel.sign(chosen);

    assertThat(fake.written).containsOnlyKeys(chosen);
    assertThat(viewModel.lastSignedProperty().get()).isEqualTo(chosen);
  }

  @Test
  void theOriginalIsNeverReplaced() {
    openAndReadCard();

    viewModel.sign(FakeUi.INPUT.toAbsolutePath());

    assertThat(fake.written).isEmpty();
    assertThat(fake.signRequests).isEmpty();
    assertThat(viewModel.statusProperty().get().message())
        .contains("distinto del documento original");
  }

  @Test
  void openingADocumentReportsItsActiveContentAndClosingClearsIt() {
    fake.activeContent =
        java.util.Set.of(io.github.keynercm.firmador.domain.ActiveContent.JAVASCRIPT);

    viewModel.openDocument(FakeUi.INPUT);

    assertThat(viewModel.activeContentProperty().get())
        .containsExactly(io.github.keynercm.firmador.domain.ActiveContent.JAVASCRIPT);
    viewModel.closeDocument();
    assertThat(viewModel.activeContentProperty().get()).isEmpty();
  }
}
