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
}
