package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.SigningRecord;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel.FileState;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel.Row;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Firmados recientemente, debajo de la zona para soltar de Firmar. */
final class RecentDocuments extends VBox {

  private final HistoryViewModel model;
  private final Consumer<String> openUri;
  private final VBox list = new VBox(6);

  /**
   * Crea el panel; se oculta mientras no haya firmas en el historial.
   *
   * @param model ViewModel del historial
   * @param openUri abre un archivo o carpeta con la aplicación del sistema
   * @param showHistory lleva a la sección Historial
   */
  RecentDocuments(HistoryViewModel model, Consumer<String> openUri, Runnable showHistory) {
    super(8);
    this.model = model;
    this.openUri = openUri;
    getStyleClass().add("recent-documents");
    setPrefWidth(560);
    setMaxWidth(560);

    Label title = new Label(tr("Firmados recientemente"));
    title.getStyleClass().add("strong");
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    Button all = new Button(tr("Ver el historial"));
    all.getStyleClass().add("link-button");
    all.setOnAction(event -> showHistory.run());
    HBox header = new HBox(8, title, spacer, all);
    header.setAlignment(Pos.CENTER_LEFT);
    getChildren().addAll(header, list);

    visibleProperty().bind(Bindings.isNotEmpty(model.recent()));
    managedProperty().bind(visibleProperty());
    model.recent().addListener((ListChangeListener<Row>) change -> rebuild());
    rebuild();
  }

  private void rebuild() {
    list.getChildren().setAll(model.recent().stream().map(this::row).toList());
  }

  private Node row(Row row) {
    SigningRecord record = row.record();
    StackPane badge = new StackPane(Icons.icon(Icons.DOCUMENT, 14, "icon-primary"));
    badge.getStyleClass().add("entry-badge");
    badge.setMinSize(26, 26);
    badge.setMaxSize(26, 26);
    Label name = new Label(record.documentName());
    name.getStyleClass().add("strong");
    name.setTooltip(new Tooltip(record.signedPath()));
    Label when = new Label();
    when.getStyleClass().add("muted-small");
    VBox text = new VBox(1, name, when);
    text.setMinWidth(0);
    HBox.setHgrow(text, Priority.ALWAYS);

    Button open = new Button(tr("Abrir"));
    open.getStyleClass().add("link-button");
    open.setMinWidth(Region.USE_PREF_SIZE);
    open.setAccessibleText(tr("Abrir el firmado de %s", record.documentName()));
    open.setOnAction(event -> openUri.accept(row.signedPath().toUri().toString()));
    Button folder = new Button();
    folder.setGraphic(Icons.icon(Icons.FOLDER, 16, "icon-primary"));
    folder.getStyleClass().add("icon-button");
    folder.setAccessibleText(tr("Mostrar la carpeta de %s", record.documentName()));
    folder.setTooltip(new Tooltip(tr("Mostrar la carpeta")));
    folder.setOnAction(event ->
        Optional.ofNullable(row.signedPath().getParent())
            .ifPresent(parent -> openUri.accept(parent.toUri().toString())));

    Runnable update =
        () -> {
          boolean missing = row.stateProperty().get() == FileState.MISSING;
          when.setText(model.when(row) + (missing ? " · " + FileState.MISSING.description() : ""));
          open.setDisable(missing);
          folder.setDisable(missing);
        };
    // Débil y retenido por la fila que se muestra: al reconstruir la lista, los escuchas de las
    // filas
    // anteriores se van con ellas en lugar de acumularse en el historial.
    ChangeListener<FileState> listener = (observable, previous, next) -> update.run();
    row.stateProperty().addListener(new WeakChangeListener<>(listener));
    update.run();

    HBox line = new HBox(10, badge, text, open, folder);
    line.getProperties().put(ChangeListener.class, listener);
    line.setAlignment(Pos.CENTER_LEFT);
    line.getStyleClass().add("recent-row");
    return line;
  }
}
