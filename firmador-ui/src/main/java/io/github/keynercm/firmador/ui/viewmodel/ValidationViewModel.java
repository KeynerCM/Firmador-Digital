package io.github.keynercm.firmador.ui.viewmodel;

import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import java.nio.file.Path;
import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** Estado y acciones de la pantalla de validación. */
public final class ValidationViewModel {

  private final UiServices services;
  private final UiExecutor executor;
  private final ObservableList<SignatureCheck> signatures = FXCollections.observableArrayList();
  private final BooleanProperty busy = new SimpleBooleanProperty(false);
  private final ObjectProperty<Status> status =
      new SimpleObjectProperty<>(
          new Status(Status.Kind.IDLE, "Abra un PDF firmado para validarlo."));

  /**
   * Crea el ViewModel.
   *
   * @param services casos de uso y servicios
   * @param executor ejecutor del trabajo en segundo plano
   */
  public ValidationViewModel(UiServices services, UiExecutor executor) {
    this.services = Objects.requireNonNull(services, "services");
    this.executor = Objects.requireNonNull(executor, "executor");
  }

  /**
   * Valida las firmas de un PDF.
   *
   * @param path archivo
   */
  public void validate(Path path) {
    busy.set(true);
    signatures.clear();
    status.set(Status.working("Validando " + path.getFileName() + "…"));
    executor.run(
        () -> {
          PdfDocument document = services.files().read(path);
          return services.validateDocument().validate(document);
        },
        report -> {
          signatures.setAll(report.signatures());
          busy.set(false);
          long valid = report.signatures().stream().filter(SignatureCheck::isValidLongTerm).count();
          status.set(
              report.signatures().isEmpty()
                  ? Status.info("El documento no tiene firmas.")
                  : valid == report.signatures().size()
                      ? Status.success(
                          "Todas las firmas son válidas a largo plazo (" + valid + ").")
                      : Status.error(
                          valid
                              + " de "
                              + report.signatures().size()
                              + " firmas son válidas a largo plazo."));
        },
        error -> {
          busy.set(false);
          status.set(Status.error(Status.messageOf(error)));
        });
  }

  /** {@return firmas del último documento validado} */
  public ObservableList<SignatureCheck> signatures() {
    return signatures;
  }

  /** {@return si hay una validación en curso} */
  public BooleanProperty busyProperty() {
    return busy;
  }

  /** {@return mensaje de estado} */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }
}
