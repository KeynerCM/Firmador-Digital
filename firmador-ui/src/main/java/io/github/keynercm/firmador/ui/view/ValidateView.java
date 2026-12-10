package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.viewmodel.ValidationViewModel;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Pantalla de validación: elegir un PDF y ver el resultado de cada firma. */
final class ValidateView extends BorderPane {

  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());

  ValidateView(ValidationViewModel model) {
    getStyleClass().add("validate-view");
    DropZone dropZone = new DropZone("Valide un documento firmado", model::validate);
    dropZone.setPrefHeight(220);
    dropZone.disableProperty().bind(model.busyProperty());

    ListView<SignatureCheck> list = new ListView<>(model.signatures());
    list.setPlaceholder(new Label("Aquí aparecerán las firmas del documento."));
    list.setCellFactory(view -> new SignatureCell());

    VBox content = new VBox(16, dropZone, new StatusLabel(model.statusProperty()), list);
    content.setPadding(new Insets(20));
    setCenter(content);
  }

  /** Celda con el resultado de una firma. */
  private static final class SignatureCell extends ListCell<SignatureCheck> {
    @Override
    protected void updateItem(SignatureCheck check, boolean empty) {
      super.updateItem(check, empty);
      if (empty || check == null) {
        setGraphic(null);
        setText(null);
        return;
      }
      boolean valid = check.isValidLongTerm();
      Label badge =
          new Label(
              valid
                  ? "✔ Válida"
                  : check.indication().name().equals("TOTAL_FAILED")
                      ? "✖ Inválida"
                      : "⚠ Indeterminada");
      badge
          .getStyleClass()
          .addAll(
              "badge",
              valid
                  ? "badge-ok"
                  : check.indication().name().equals("TOTAL_FAILED")
                      ? "badge-error"
                      : "badge-warn");
      Label name = new Label(StampValues.displayName(check.signerName()));
      name.getStyleClass().add("signer");
      Label details =
          new Label(
              "Nivel "
                  + check
                      .level()
                      .map(level -> level.name().replace('_', '-'))
                      .orElse("no PAdES Baseline")
                  + " · "
                  + check.indication()
                  + check.subIndication().map(sub -> " (" + sub + ")").orElse("")
                  + check.signingTime().map(time -> " · " + TIME.format(time)).orElse(""));
      details.getStyleClass().add("muted");
      HBox row = new HBox(12, badge, new VBox(2, name, details));
      row.setAlignment(Pos.CENTER_LEFT);
      row.setPadding(new Insets(8));
      setGraphic(row);
      setText(null);
    }
  }
}
