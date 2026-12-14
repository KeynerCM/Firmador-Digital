package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import io.github.keynercm.firmador.ui.viewmodel.Status;
import java.nio.file.Path;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Capas sobre la pantalla de firma: trabajo en curso y resultado. */
final class Overlays {

  private Overlays() {}

  /** Capa translúcida con un indicador mientras se lee la tarjeta o se firma. */
  static StackPane busy(SignViewModel model) {
    return busy(model.busyProperty(), model.statusProperty());
  }

  /** Capa translúcida con un indicador y el mensaje del trabajo en curso. */
  static StackPane busy(ObservableBooleanValue working, ObservableValue<Status> status) {
    ProgressIndicator spinner = new ProgressIndicator();
    spinner.setMaxSize(56, 56);
    Label message = new Label();
    message.getStyleClass().add("overlay-message");
    message.setWrapText(true);
    message.textProperty().bind(status.map(Status::message));
    VBox card = new VBox(16, spinner, message);
    card.getStyleClass().add("overlay-card");
    card.setAlignment(Pos.CENTER);
    card.setMaxSize(420, 220);
    StackPane overlay = new StackPane(card);
    overlay.getStyleClass().add("overlay");
    overlay.visibleProperty().bind(working);
    return overlay;
  }

  /**
   * Tarjeta de éxito con las acciones siguientes.
   *
   * @param validate abre el documento firmado en la sección Validar
   */
  static StackPane success(SignViewModel model, Consumer<String> openUri, Consumer<Path> validate) {
    BooleanProperty shown = new SimpleBooleanProperty(false);
    model.lastSignedProperty().addListener((observable, previous, next) -> shown.set(next != null));

    StackPane mark = new StackPane(Icons.icon(Icons.CHECK, 40, "icon-on-accent"));
    mark.getStyleClass().add("success-circle");
    mark.setMinSize(84, 84);
    mark.setMaxSize(84, 84);
    Label title = new Label(tr("¡Documento firmado!"));
    title.getStyleClass().add("success-title");
    Label file = new Label();
    file.getStyleClass().add("success-file");
    file.textProperty()
        .bind(
            model.lastSignedProperty().map(path -> String.valueOf(path.getFileName())).orElse(""));
    Label detail = new Label(tr("Firma PAdES-BASELINE-LTA con sello de tiempo, verificada."));
    detail.getStyleClass().add("muted");

    Button open = action(tr("Abrir documento"), Icons.DOCUMENT, "primary");
    open.setOnAction(event -> openPath(model.lastSignedProperty().get(), false, openUri));
    Button folder = action(tr("Mostrar carpeta"), Icons.FOLDER, "secondary");
    folder.setOnAction(event -> openPath(model.lastSignedProperty().get(), true, openUri));
    Button check = action(tr("Validar firma"), Icons.SHIELD, "secondary");
    check.setOnAction(event -> {
      Path signed = model.lastSignedProperty().get();
      if (signed != null) {
        shown.set(false);
        validate.accept(signed);
      }
    });
    Button another = action(tr("Firmar otro"), Icons.UPLOAD, "secondary");
    another.setOnAction(event -> {
      shown.set(false);
      model.closeDocument();
    });
    Button close = new Button();
    close.setGraphic(Icons.icon(Icons.CLOSE, 16, "icon-muted"));
    close.getStyleClass().add("icon-button");
    close.setAccessibleText(tr("Cerrar"));
    close.setOnAction(event -> shown.set(false));
    HBox closeRow = new HBox(close);
    closeRow.setAlignment(Pos.TOP_RIGHT);

    HBox actions = new HBox(10, open, folder, check, another);
    actions.setAlignment(Pos.CENTER);
    VBox card = new VBox(14, closeRow, mark, title, file, detail, actions);
    card.getStyleClass().addAll("overlay-card", "success-card");
    card.setAlignment(Pos.TOP_CENTER);
    card.setMaxSize(700, 380);
    StackPane overlay = new StackPane(card);
    overlay.getStyleClass().add("overlay");
    overlay.visibleProperty().bind(shown.and(model.busyProperty().not()));
    return overlay;
  }

  private static Button action(String text, String icon, String style) {
    Button button = new Button(text, iconFor(icon, style));
    button.getStyleClass().add(style);
    return button;
  }

  private static Node iconFor(String icon, String style) {
    return Icons.icon(icon, 16, "primary".equals(style) ? "icon-on-accent" : "icon-primary");
  }

  static void openPath(Path path, boolean folder, Consumer<String> openUri) {
    if (path == null) {
      return;
    }
    Path target = folder ? path.toAbsolutePath().getParent() : path.toAbsolutePath();
    if (target != null) {
      openUri.accept(target.toUri().toString());
    }
  }
}
