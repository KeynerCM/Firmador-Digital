package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.viewmodel.Status;
import io.github.keynercm.firmador.ui.viewmodel.ValidationViewModel;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Pantalla de validación: resumen del documento y una tarjeta por firma. */
final class ValidateView extends StackPane {

  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());

  private final VBox results = new VBox(12);

  ValidateView(ValidationViewModel model) {
    getStyleClass().add("validate-view");
    DropZone dropZone =
        new DropZone(
            "Valide un documento firmado",
            "Compruebe quién firmó, cuándo y si la firma conserva su validez a largo plazo.",
            model::validate);
    dropZone.setMinHeight(300);
    dropZone.disableProperty().bind(model.busyProperty());

    StatusLabel summary = new StatusLabel(model.statusProperty());
    summary.getStyleClass().add("summary");
    summary
        .visibleProperty()
        .bind(model.statusProperty().map(status -> status.kind() != Status.Kind.IDLE));
    summary.managedProperty().bind(summary.visibleProperty());

    model.signatures().addListener((ListChangeListener<SignatureCheck>) change -> refresh(model));

    ProgressIndicator spinner = new ProgressIndicator();
    spinner.setMaxSize(40, 40);
    spinner.visibleProperty().bind(model.busyProperty());
    spinner.managedProperty().bind(model.busyProperty());

    VBox column = new VBox(18, dropZone, spinner, summary, results);
    column.setPadding(new Insets(24));
    column.setMaxWidth(900);
    column.setAlignment(Pos.TOP_CENTER);
    StackPane center = new StackPane(column);
    StackPane.setAlignment(column, Pos.TOP_CENTER);
    ScrollPane scroll = new ScrollPane(center);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("plain-scroll");
    getChildren().add(scroll);
  }

  private void refresh(ValidationViewModel model) {
    results.getChildren().setAll(model.signatures().stream().map(ValidateView::card).toList());
  }

  private static Node card(SignatureCheck check) {
    boolean valid = check.isValidLongTerm();
    boolean failed = check.indication() == Indication.TOTAL_FAILED;
    String tone = valid ? "ok" : failed ? "error" : "warn";

    StackPane icon =
        new StackPane(
            Icons.icon(
                valid ? Icons.CHECK : failed ? Icons.CLOSE : Icons.WARNING, 20, "icon-on-accent"));
    icon.getStyleClass().addAll("result-icon", "result-icon-" + tone);
    icon.setMinSize(40, 40);
    icon.setMaxSize(40, 40);

    Label name = new Label(StampValues.displayName(check.signerName()));
    name.getStyleClass().add("signer");
    Label verdict =
        new Label(
            valid
                ? "Firma válida a largo plazo"
                : failed ? "Firma inválida" : "Validez indeterminada");
    verdict.getStyleClass().addAll("verdict", "verdict-" + tone);
    Label details =
        new Label(
            "Nivel "
                + check
                    .level()
                    .map(level -> level.name().replace('_', '-'))
                    .orElse("no PAdES Baseline")
                + check.signingTime().map(time -> " · Firmado el " + TIME.format(time)).orElse("")
                + check.subIndication().map(sub -> " · " + sub).orElse(""));
    details.getStyleClass().add("muted");
    details.setWrapText(true);

    HBox row = new HBox(14, icon, new VBox(4, name, verdict, details));
    row.setAlignment(Pos.CENTER_LEFT);
    row.getStyleClass().addAll("result-card", "result-" + tone);
    return row;
  }
}
