package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import io.github.keynercm.firmador.ui.UiExecutor;
import java.nio.charset.StandardCharsets;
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

  @Test
  void keepsTheDetailedValidationOfTheDocument() {
    FakeUi fake = new FakeUi();
    fake.validationReport = new ValidationReport(List.of(FakeUi.check("a", true)));
    ValidationViewModel viewModel = viewModel(fake);

    viewModel.validate(FILE);

    assertThat(viewModel.validationProperty().get().documentName()).isEqualTo("validar.pdf");
    assertThat(viewModel.validationProperty().get().sha256()).hasSize(64);
    assertThat(viewModel.documentPathProperty().get()).isEqualTo(FILE);
    assertThat(viewModel.canExtendBinding().get()).isFalse();
  }

  @Test
  void extendsSignaturesWithoutLongTermValidityAndShowsTheNewDocument() {
    FakeUi fake = new FakeUi();
    fake.validationReport =
        new ValidationReport(
            List.of(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B)));
    fake.extendedReport =
        new ValidationReport(
            List.of(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    ValidationViewModel viewModel = viewModel(fake);
    viewModel.validate(FILE);
    assertThat(viewModel.canExtendBinding().get()).isTrue();

    viewModel.extend();

    Path extended = Path.of("validar-lta.pdf");
    assertThat(fake.written).containsOnlyKeys(extended);
    assertThat(viewModel.documentPathProperty().get()).isEqualTo(extended);
    assertThat(viewModel.lastSavedProperty().get()).isEqualTo(extended);
    assertThat(viewModel.signatures())
        .singleElement()
        .satisfies(c -> assertThat(c.isValidLongTerm()).isTrue());
    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    assertThat(viewModel.canExtendBinding().get()).isFalse();
  }

  @Test
  void anExtensionThatDoesNotReachLtaIsNotSaved() {
    FakeUi fake = new FakeUi();
    fake.validationReport =
        new ValidationReport(
            List.of(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B)));
    fake.extendedReport =
        new ValidationReport(
            List.of(FakeUi.check("a", Indication.INDETERMINATE, SignatureLevel.B_LTA)));
    ValidationViewModel viewModel = viewModel(fake);
    viewModel.validate(FILE);

    viewModel.extend();

    assertThat(fake.written).isEmpty();
    assertThat(viewModel.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(viewModel.statusProperty().get().message()).contains("no se guardó");
    assertThat(viewModel.documentPathProperty().get()).isEqualTo(FILE);
  }

  @Test
  void exportsTheReportInEachFormat() {
    FakeUi fake = new FakeUi();
    fake.validationReport = new ValidationReport(List.of(FakeUi.check("a", true)));
    ValidationViewModel viewModel = viewModel(fake);
    viewModel.validate(FILE);
    Path pdf = Path.of("validar-informe.pdf");

    viewModel.exportReport(ReportFormat.PDF, pdf);
    viewModel.exportReport(ReportFormat.JSON, Path.of("datos.json"));

    assertThat(viewModel.reportFormats()).containsExactly(ReportFormat.PDF, ReportFormat.JSON);
    assertThat(viewModel.suggestedReportName(ReportFormat.PDF)).isEqualTo("validar-informe.pdf");
    assertThat(new String(fake.reports.get(pdf), StandardCharsets.UTF_8))
        .isEqualTo("%PDF-informe validar.pdf");
    assertThat(fake.reports).containsKey(Path.of("datos.json"));
    assertThat(viewModel.lastSavedProperty().get()).isEqualTo(Path.of("datos.json"));
    assertThat(viewModel.statusProperty().get().message()).contains("Informe guardado");
  }

  @Test
  void nothingIsExportedBeforeValidating() {
    FakeUi fake = new FakeUi();
    ValidationViewModel viewModel = viewModel(fake);

    viewModel.exportReport(ReportFormat.PDF, Path.of("x.pdf"));
    viewModel.extend();

    assertThat(fake.reports).isEmpty();
    assertThat(fake.written).isEmpty();
    assertThat(viewModel.suggestedReportName(ReportFormat.JSON))
        .isEqualTo("documento-informe.json");
  }

  @Test
  void theExtendedCopyCanBeSavedWhereTheUserChose() {
    FakeUi fake = new FakeUi();
    fake.validationReport =
        new ValidationReport(
            List.of(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B)));
    fake.extendedReport =
        new ValidationReport(
            List.of(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    ValidationViewModel viewModel = viewModel(fake);
    viewModel.validate(FILE);
    Path chosen = Path.of("archivo", "validar-lta.pdf");

    assertThat(viewModel.suggestedExtendedPath()).isEqualTo(Path.of("validar-lta.pdf"));
    viewModel.extend(FILE);
    assertThat(fake.written).isEmpty();

    viewModel.extend(chosen);

    assertThat(fake.written).containsOnlyKeys(chosen);
    assertThat(viewModel.documentPathProperty().get()).isEqualTo(chosen);
  }
}
