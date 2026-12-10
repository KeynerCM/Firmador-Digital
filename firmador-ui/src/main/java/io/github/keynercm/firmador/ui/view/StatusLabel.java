package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.ui.viewmodel.Status;
import javafx.beans.value.ObservableValue;
import javafx.scene.control.Label;

/** Etiqueta de estado cuyo estilo cambia según el tipo de mensaje. */
final class StatusLabel extends Label {

  StatusLabel(ObservableValue<Status> status) {
    getStyleClass().add("status");
    setWrapText(true);
    // Ocupa el ancho disponible y crece en alto para que el mensaje no se corte.
    setMaxWidth(Double.MAX_VALUE);
    setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
    update(status.getValue());
    status.addListener((observable, previous, next) -> update(next));
  }

  private void update(Status status) {
    getStyleClass().removeIf(style -> style.startsWith("status-"));
    getStyleClass().add("status-" + status.kind().name().toLowerCase(java.util.Locale.ROOT));
    setText(status.message());
  }
}
