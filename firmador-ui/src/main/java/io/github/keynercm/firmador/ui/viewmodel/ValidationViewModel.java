package io.github.keynercm.firmador.ui.viewmodel;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.application.ExtendToLongTermUseCase;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.ValidationReportExporter;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Estado y acciones de la pantalla de validación: resultado detallado de cada firma, informe
 * exportable (RF-08) y ampliación a largo plazo de firmas que no la tienen (RF-09).
 */
public final class ValidationViewModel {

  private final UiServices services;
  private final UiExecutor executor;
  private final ObservableList<SignatureCheck> signatures = FXCollections.observableArrayList();
  private final ObjectProperty<DocumentValidation> validation = new SimpleObjectProperty<>();
  private final ObjectProperty<Path> documentPath = new SimpleObjectProperty<>();
  private final ObjectProperty<Path> lastSaved = new SimpleObjectProperty<>();
  private final BooleanProperty busy = new SimpleBooleanProperty(false);
  private final ObjectProperty<Status> status =
      new SimpleObjectProperty<>(
          new Status(Status.Kind.IDLE, tr("Abra un PDF firmado para validarlo.")));
  private final BooleanBinding canExtend;

  /**
   * Crea el ViewModel.
   *
   * @param services casos de uso y servicios
   * @param executor ejecutor del trabajo en segundo plano
   */
  public ValidationViewModel(UiServices services, UiExecutor executor) {
    this.services = Objects.requireNonNull(services, "services");
    this.executor = Objects.requireNonNull(executor, "executor");
    this.canExtend =
        Bindings.createBooleanBinding(
            () ->
                !busy.get()
                    && validation.get() != null
                    && ExtendToLongTermUseCase.canExtend(validation.get().report()),
            validation,
            busy);
  }

  /**
   * Valida las firmas de un PDF.
   *
   * @param path archivo
   */
  public void validate(Path path) {
    busy.set(true);
    signatures.clear();
    validation.set(null);
    lastSaved.set(null);
    status.set(Status.working(tr("Validando %s…", path.getFileName())));
    executor.run(
        () -> services.validateDocument().validateInDetail(services.files().read(path)),
        result -> show(path, result, summary(result)),
        this::fail);
  }

  /**
   * Amplía a largo plazo (LTA) las firmas del documento validado y muestra la validación del
   * documento ampliado, que se guarda junto al original con el sufijo {@code -lta}.
   */
  public void extend() {
    extend(null);
  }

  /**
   * Ruta sugerida para el documento ampliado: junto al original, con el sufijo {@code -lta}.
   *
   * @return la ruta sugerida, o {@code null} si no hay documento
   */
  public Path suggestedExtendedPath() {
    Path source = documentPath.get();
    return source == null ? null : services.files().extendedPathFor(source);
  }

  /**
   * Amplía las firmas y guarda el resultado donde eligió el usuario.
   *
   * @param chosenTarget archivo elegido en el diálogo de guardar; {@code null} para guardarlo junto
   *     al original con el sufijo -lta
   */
  public void extend(Path chosenTarget) {
    Path source = documentPath.get();
    if (!canExtend.get() || source == null) {
      return;
    }
    if (SignViewModel.sameFile(chosenTarget, source)) {
      status.set(
          Status.error(
              tr("Elija un nombre distinto del documento original: el original no se reemplaza.")));
      return;
    }
    busy.set(true);
    status.set(
        Status.working(
            tr("Ampliando las firmas: obteniendo sellos de tiempo y datos de validación…")));
    executor.run(
        () -> {
          PdfDocument extended = services.extendToLongTerm().extend(services.files().read(source));
          Path target =
              chosenTarget == null ? services.files().extendedPathFor(source) : chosenTarget;
          if (chosenTarget == null) {
            services.files().writeNew(target, extended);
          } else {
            services.files().writeChosen(target, extended);
          }
          return new Extended(
              target,
              services
                  .validateDocument()
                  .validateInDetail(
                      PdfDocument.of(String.valueOf(target.getFileName()), extended.content())));
        },
        extended -> {
          show(
              extended.path(),
              extended.validation(),
              Status.success(
                  tr(
                      "Firmas ampliadas a largo plazo (PAdES-BASELINE-LTA verificado): %s",
                      extended.path().getFileName())));
          lastSaved.set(extended.path());
        },
        this::fail);
  }

  /**
   * Guarda el informe de la validación actual.
   *
   * @param format formato del informe
   * @param target archivo elegido por el usuario
   */
  public void exportReport(ReportFormat format, Path target) {
    DocumentValidation current = validation.get();
    if (current == null || busy.get()) {
      return;
    }
    ValidationReportExporter exporter = exporter(format);
    busy.set(true);
    status.set(Status.working(tr("Generando el informe…")));
    executor.run(
        () -> {
          services.files().writeReport(target, exporter.export(current));
          return target;
        },
        saved -> {
          busy.set(false);
          lastSaved.set(saved);
          status.set(Status.success(tr("Informe guardado: %s", saved.getFileName())));
        },
        this::fail);
  }

  /**
   * Nombre sugerido para el informe, a partir del documento validado.
   *
   * @param format formato del informe
   * @return por ejemplo {@code contrato-informe.pdf}
   */
  public String suggestedReportName(ReportFormat format) {
    Path path = documentPath.get();
    String name = path == null ? tr("documento") : String.valueOf(path.getFileName());
    String base =
        name.toLowerCase(Locale.ROOT).endsWith(".pdf")
            ? name.substring(0, name.length() - ".pdf".length())
            : name;
    return base + tr("-informe") + "." + format.extension();
  }

  /** {@return formatos de informe disponibles} */
  public List<ReportFormat> reportFormats() {
    return services.reportExporters().stream().map(ValidationReportExporter::format).toList();
  }

  private ValidationReportExporter exporter(ReportFormat format) {
    return services.reportExporters().stream()
        .filter(exporter -> exporter.format() == format)
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException(tr("Formato no disponible: %s", format)));
  }

  private void show(Path path, DocumentValidation result, Status message) {
    documentPath.set(path);
    validation.set(result);
    signatures.setAll(result.report().signatures());
    busy.set(false);
    status.set(message);
  }

  private static Status summary(DocumentValidation result) {
    List<SignatureCheck> checks = result.report().signatures();
    long valid = checks.stream().filter(SignatureCheck::isValidLongTerm).count();
    if (checks.isEmpty()) {
      return Status.info(tr("El documento no tiene firmas."));
    }
    if (valid == checks.size()) {
      return Status.success(tr("Todas las firmas son válidas a largo plazo (%d).", valid));
    }
    return Status.error(tr("%d de %d firmas son válidas a largo plazo.", valid, checks.size()));
  }

  private void fail(Throwable error) {
    busy.set(false);
    status.set(Status.error(Status.messageOf(error)));
  }

  private record Extended(Path path, DocumentValidation validation) {}

  /** {@return firmas del último documento validado} */
  public ObservableList<SignatureCheck> signatures() {
    return signatures;
  }

  /** {@return validación completa del último documento} */
  public ObjectProperty<DocumentValidation> validationProperty() {
    return validation;
  }

  /** {@return archivo validado} */
  public ObjectProperty<Path> documentPathProperty() {
    return documentPath;
  }

  /** {@return último archivo guardado (informe o documento ampliado)} */
  public ObjectProperty<Path> lastSavedProperty() {
    return lastSaved;
  }

  /** {@return si hay trabajo en curso} */
  public BooleanProperty busyProperty() {
    return busy;
  }

  /** {@return mensaje de estado} */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }

  /** {@return si se pueden ampliar las firmas del documento a largo plazo} */
  public BooleanBinding canExtendBinding() {
    return canExtend;
  }
}
