package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.SigningRecord;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel.FileState;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel.Row;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Sección «Historial»: las firmas hechas con el programa, con búsqueda y el estado actual de cada
 * archivo firmado.
 */
final class HistoryView extends BorderPane {

  private static final double CONTENT_WIDTH = 900;

  private final HistoryViewModel model;
  private final Consumer<Path> validate;
  private final Consumer<String> openUri;

  /**
   * Crea la sección.
   *
   * @param model ViewModel del historial
   * @param validate abre un documento en Validar
   * @param openUri abre un archivo o carpeta con la aplicación del sistema
   */
  HistoryView(HistoryViewModel model, Consumer<Path> validate, Consumer<String> openUri) {
    this.model = model;
    this.validate = validate;
    this.openUri = openUri;
    getStyleClass().add("settings-view");

    Label title = new Label(tr("Historial"));
    title.getStyleClass().add("section-title");
    Label summary = new Label();
    summary.getStyleClass().add("muted");
    summary.textProperty().bind(model.summaryBinding());
    TextField search = new TextField();
    search.setPromptText(tr("Buscar por nombre, firmante o carpeta"));
    search.setAccessibleText(tr("Buscar en el historial"));
    search.setPrefColumnCount(26);
    search.textProperty().bindBidirectional(model.searchProperty());
    Button refresh = new Button();
    refresh.setGraphic(Icons.icon(Icons.REFRESH, 16, "icon-primary"));
    refresh.getStyleClass().add("icon-button");
    refresh.setAccessibleText(tr("Volver a revisar los archivos"));
    refresh.setTooltip(new Tooltip(tr("Volver a revisar los archivos")));
    refresh.setOnAction(event -> model.refresh());
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    HBox top = new HBox(12, new VBox(2, title, summary), spacer, search, refresh);
    top.setAlignment(Pos.CENTER_LEFT);

    Label disabled =
        new Label(
            tr(
                "El historial está desactivado en Ajustes: las firmas nuevas no se anotan. Las"
                    + " anteriores siguen aquí hasta que las borre."));
    disabled.getStyleClass().add("change-warning");
    disabled.setGraphic(Icons.icon(Icons.WARNING, 14, "icon-warn"));
    disabled.setWrapText(true);
    disabled.setMaxWidth(Double.MAX_VALUE);
    disabled.visibleProperty().bind(model.enabledProperty().not());
    disabled.managedProperty().bind(disabled.visibleProperty());

    ListView<Row> list = new ListView<>(model.rows());
    list.getStyleClass().add("batch-list");
    list.setCellFactory(view -> new RecordCell());
    // La lista recibe el foco con Tab: con las flechas se recorre y se llega a las acciones de cada
    // firma sin mouse.
    list.setAccessibleText(tr("Historial de firmas"));
    Label empty =
        new Label(tr("Cuando firme un documento, aparecerá aquí con su fecha y su SHA-256."));
    empty.getStyleClass().add("muted");
    empty.setWrapText(true);
    list.setPlaceholder(empty);
    VBox.setVgrow(list, Priority.ALWAYS);

    VBox content = new VBox(14, top, disabled, list);
    content.setPadding(new Insets(24, 24, 12, 24));
    content.setMaxWidth(CONTENT_WIDTH);
    StackPane centered = new StackPane(content);
    StackPane.setAlignment(content, Pos.TOP_CENTER);

    setCenter(centered);
    setBottom(footer());
  }

  private Node footer() {
    StatusLabel status = new StatusLabel(model.statusProperty());
    HBox.setHgrow(status, Priority.ALWAYS);

    BooleanProperty confirming = new SimpleBooleanProperty();
    Button clear = new Button(tr("Borrar historial…"));
    clear.getStyleClass().addAll("link-button", "danger-link");
    clear.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(model.rows()));
    clear.setOnAction(event -> confirming.set(true));
    Label question = new Label(tr("¿Borrar todas las anotaciones? Los documentos no se tocan."));
    question.getStyleClass().add("strong");
    Button yes = new Button(tr("Sí, borrar"));
    yes.getStyleClass().add("danger-link");
    yes.setOnAction(event -> {
      confirming.set(false);
      model.clear();
    });
    Button no = new Button(tr("Cancelar"));
    no.setOnAction(event -> confirming.set(false));
    HBox confirm = new HBox(10, question, no, yes);
    confirm.setAlignment(Pos.CENTER_RIGHT);
    confirm.visibleProperty().bind(confirming);
    confirm.managedProperty().bind(confirming);
    clear.visibleProperty().bind(confirming.not());
    clear.managedProperty().bind(clear.visibleProperty());

    HBox footer = new HBox(10, status, clear, confirm);
    footer.setAlignment(Pos.CENTER_RIGHT);
    footer.getStyleClass().add("side-footer");
    return footer;
  }

  /** Fila: documento, firmante y fecha, ruta del firmado, estado y acciones. */
  private final class RecordCell extends ListCell<Row> {
    private Row shown;
    private InvalidationListener refresh;

    @Override
    protected void updateItem(Row row, boolean empty) {
      super.updateItem(row, empty);
      setText(null);
      if (shown != null && refresh != null) {
        shown.stateProperty().removeListener(refresh);
      }
      shown = null;
      refresh = null;
      if (empty || row == null) {
        setGraphic(null);
        return;
      }
      SigningRecord record = row.record();
      StackPane badge = new StackPane(Icons.icon(Icons.DOCUMENT, 16, "icon-primary"));
      badge.getStyleClass().add("entry-badge");
      badge.setMinSize(30, 30);
      badge.setMaxSize(30, 30);

      Label name = new Label(record.documentName());
      name.getStyleClass().add("strong");
      Label who = new Label(record.signer() + " · " + model.when(row));
      who.getStyleClass().add("muted");
      Label where = new Label(record.signedPath());
      where.getStyleClass().add("muted-small");
      where.setTooltip(new Tooltip(record.signedPath()));
      Label hash = new Label("SHA-256 " + record.sha256().substring(0, 16) + "…");
      hash.getStyleClass().add("muted-small");
      Button copy = new Button(tr("Copiar"));
      copy.getStyleClass().add("link-button");
      copy.setAccessibleText(tr("Copiar el SHA-256 de %s", record.documentName()));
      copy.setOnAction(event -> {
        ClipboardContent content = new ClipboardContent();
        content.putString(record.sha256());
        Clipboard.getSystemClipboard().setContent(content);
      });
      HBox hashRow = new HBox(4, hash, copy);
      hashRow.setAlignment(Pos.CENTER_LEFT);
      VBox text = new VBox(2, name, who, where, hashRow);
      HBox.setHgrow(text, Priority.ALWAYS);
      text.setMinWidth(0);

      Label state = new Label();
      Button validateButton =
          new Button(tr("Validar"), Icons.icon(Icons.SHIELD, 14, "icon-primary"));
      validateButton.setOnAction(event -> validate.accept(row.signedPath()));
      Button folder = new Button();
      folder.setGraphic(Icons.icon(Icons.FOLDER, 16, "icon-primary"));
      folder.getStyleClass().add("icon-button");
      folder.setAccessibleText(tr("Mostrar la carpeta de %s", record.documentName()));
      folder.setTooltip(new Tooltip(tr("Mostrar la carpeta")));
      folder.setOnAction(event ->
          Optional.ofNullable(row.signedPath().getParent())
              .ifPresent(parent -> openUri.accept(parent.toUri().toString())));
      Button remove = new Button();
      remove.setGraphic(Icons.icon(Icons.CLOSE, 14, "icon-muted"));
      remove.getStyleClass().add("icon-button");
      remove.setAccessibleText(tr("Quitar %s del historial", record.documentName()));
      remove.setTooltip(new Tooltip(tr("Quitar del historial (el documento no se toca)")));
      remove.setOnAction(event -> model.remove(row));

      HBox actions = new HBox(4, validateButton, folder, remove);
      actions.setAlignment(Pos.CENTER_RIGHT);
      VBox side = new VBox(8, state, actions);
      side.setAlignment(Pos.CENTER_RIGHT);
      side.setMinWidth(Region.USE_PREF_SIZE);

      Runnable update =
          () -> {
            FileState current = row.stateProperty().get();
            state.setText(current.description());
            state
                .getStyleClass()
                .setAll(
                    "state-chip",
                    switch (current) {
                      case CHECKING -> "state-signing";
                      case INTACT -> "state-signed";
                      case CHANGED -> "state-changed";
                      case MISSING -> "state-failed";
                    });
            validateButton.setDisable(current == FileState.MISSING);
            folder.setDisable(current == FileState.MISSING);
          };
      shown = row;
      refresh = observable -> update.run();
      row.stateProperty().addListener(refresh);
      update.run();

      HBox line = new HBox(12, badge, text, side);
      line.setAlignment(Pos.CENTER_LEFT);
      line.getStyleClass().add("entry-row");
      setGraphic(line);
    }
  }
}
