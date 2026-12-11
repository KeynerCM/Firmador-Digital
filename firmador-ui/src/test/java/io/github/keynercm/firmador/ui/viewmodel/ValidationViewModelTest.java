package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.ui.UiExecutor;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidationViewModelTest {

  private static final Path FILE = Path.of("validar.pdf");

  private static ValidationViewModel viewModel(FakeUi fake) {
    return new ValidationViewModel(fake.services(), UiExecutor.direct());
  }

  @Test
  void reportsWhenEverySignatureIsValidLongTerm() {
    FakeUi fake = new FakeUi();
    fake.validationReport =
        new ValidationReport(List.of(FakeUi.check("a", true), FakeUi.check("b", true)));
    ValidationViewModel viewModel = viewModel(fake);

    viewModel.validate(FILE);

    assertThat(viewModel.signatures()).hasSize(2);
    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    assertThat(viewModel.busyProperty().get()).isFalse();
  }

  @Test
  void reportsPartiallyValidDocumentsAsErrors() {
    FakeUi fake = new FakeUi();
    fake.validationReport =
        new ValidationReport(List.of(FakeUi.check("a", true), FakeUi.check("b", false)));
    ValidationViewModel viewModel = viewModel(fake);

    viewModel.validate(FILE);

    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(viewModel.statusProperty().get().message()).contains("1 de 2");
  }

  @Test
  void reportsDocumentsWithoutSignatures() {
    ValidationViewModel viewModel = viewModel(new FakeUi());

    viewModel.validate(FILE);

    assertThat(viewModel.signatures()).isEmpty();
    assertThat(viewModel.statusProperty().get().message()).contains("no tiene firmas");
  }
}
