package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.domain.RelativeStampPosition.Anchor;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.BatchViewModel;
import io.github.keynercm.firmador.ui.viewmodel.BatchViewModel.Entry;
import io.github.keynercm.firmador.ui.viewmodel.BatchViewModel.EntryState;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import io.github.keynercm.firmador.ui.viewmodel.Status;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Pantalla de firma por lotes: lista de documentos con el estado de cada uno y panel con el
 * certificado, el sello común (posición y página) y los detalles.
 */
final class BatchView extends StackPane {

  private final BatchViewModel model;
  private final SignViewModel sign;
  private final TemplateCatalog templates;
  private final ObservableValue<Settings> settings;
  private final UiExecutor executor;

  BatchView(
      BatchViewModel model,
      TemplateCatalog templates,
      ObservableValue<Settings> settings,
      UiExecutor executor,
      Consumer<String> openUri) {
    this.model = model;
    this.sign = model.sign();
    this.templates = templates;
    this.settings = settings;
    this.executor = executor;
    getStyleClass().add("batch-view");

    DropZone empty =
        new DropZone(
            "Firme varios documentos a la vez",
            "Arrastre los PDF aquí o elíjalos desde su equipo. Todos llevan su firma con el mismo"
                + " sello, en la misma posición, y cada uno se verifica en nivel LTA.",
            true,
            model::addFiles);
    empty.visibleProperty().bind(Bindings.isEmpty(model.entries()));

    Node list = documentList(openUri);
    HBox.setHgrow(list, Priority.ALWAYS);
    HBox workspace = new HBox(list, sidePanel());
    workspace.visibleProperty().bind(empty.visibleProperty().not());
    getChildren().addAll(empty, workspace);
  }

  private Node documentList(Consumer<String> openUri) {
    Label title = new Label();
    title.getStyleClass().add("section-title");
    title
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () ->
                    model.entries().size() == 1
                        ? "1 documento"
                        : model.entries().size() + " documentos",
                model.entries()));
    Button add = new Button("Agregar PDF…", Icons.icon(Icons.UPLOAD, 16, "icon-primary"));
    add.setOnAction(event -> DropZone.choosePdfs(getScene().getWindow(), model::addFiles));
    add.disableProperty().bind(model.busyProperty());
    Button clear = new Button("Quitar todos");
    clear.getStyleClass().add("link-button");
    clear.setOnAction(event -> model.clear());
    clear.disableProperty().bind(model.busyProperty());
    HBox header = new HBox(10, title, spacer(), add, clear);
    header.setAlignment(Pos.CENTER_LEFT);

    StatusLabel status = new StatusLabel(model.statusProperty());
    status.setMaxWidth(Double.MAX_VALUE);
    Button folder = new Button("Mostrar carpeta", Icons.icon(Icons.FOLDER, 16, "icon-primary"));
    folder.getStyleClass().add("secondary");
    folder.setOnAction(event -> {
      Path output = model.outputFolderProperty().get();
      if (output != null) {
        openUri.accept(output.toAbsolutePath().toUri().toString());
      }
    });
    folder
        .visibleProperty()
        .bind(model.outputFolderProperty().isNotNull().and(model.busyProperty().not()));
    folder.managedProperty().bind(folder.visibleProperty());
    HBox.setHgrow(status, Priority.ALWAYS);
    HBox statusRow = new HBox(10, status, folder);
    statusRow.setAlignment(Pos.CENTER_LEFT);

    ListView<Entry> files = new ListView<>(model.entries());
    files.getStyleClass().add("batch-list");
    files.setCellFactory(view -> new EntryCell());
    files.setPlaceholder(new Label("Agregue documentos PDF"));
    VBox.setVgrow(files, Priority.ALWAYS);

    VBox area = new VBox(14, header, statusRow, files);
    area.setPadding(new Insets(22, 24, 22, 24));
    area.getStyleClass().add("batch-area");
    // Se pueden soltar más archivos sobre la lista.
    area.setOnDragOver(event -> {
      if (!model.busyProperty().get() && !DropZone.pdfsFrom(event, true).isEmpty()) {
        event.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
      }
      event.consume();
    });
    area.setOnDragDropped(event -> {
      var dropped = DropZone.pdfsFrom(event, true);
      model.addFiles(dropped);
      event.setDropCompleted(!dropped.isEmpty());
      event.consume();
    });
    return area;
  }

  private Node sidePanel() {
    VBox steps = new VBox(14, certificateStep(), stampStep(), detailsStep());
    steps.setPadding(new Insets(18));
    steps.disableProperty().bind(model.busyProperty());
    ScrollPane scroll = new ScrollPane(steps);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("side-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);

    ProgressBar progress = new ProgressBar();
    progress.setMaxWidth(Double.MAX_VALUE);
    progress
        .progressProperty()
        .bind(
            Bindings.createDoubleBinding(
                () ->
                    model.entries().isEmpty()
                        ? 0
                        : (double) model.doneProperty().get() / model.entries().size(),
                model.doneProperty(),
                model.entries()));
    progress.visibleProperty().bind(model.busyProperty().or(model.doneProperty().greaterThan(0)));
    progress.managedProperty().bind(progress.visibleProperty());
    Label counter = new Label();
    counter.getStyleClass().add("muted-small");
    counter
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () -> model.doneProperty().get() + " de " + model.entries().size() + " terminados",
                model.doneProperty(),
                model.entries()));
    counter.visibleProperty().bind(progress.visibleProperty());
    counter.managedProperty().bind(progress.visibleProperty());

    Button start = new Button();
    start.setGraphic(Icons.icon(Icons.PEN, 18, "icon-on-accent"));
    start
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () ->
                    model.entries().size() == 1
                        ? "Firmar 1 documento"
                        : "Firmar " + model.entries().size() + " documentos",
                model.entries()));
    start.getStyleClass().addAll("primary", "sign-button");
    start.setMaxWidth(Double.MAX_VALUE);
    start.disableProperty().bind(model.canStartBinding().not());
    start.setOnAction(event -> model.start());
    start.visibleProperty().bind(model.busyProperty().not());
    start.managedProperty().bind(start.visibleProperty());

    Button cancel = new Button("Cancelar el lote", Icons.icon(Icons.CLOSE, 16, "icon-primary"));
    cancel.getStyleClass().add("secondary");
    cancel.setMaxWidth(Double.MAX_VALUE);
    cancel.setOnAction(event -> model.cancel());
    cancel.visibleProperty().bind(model.busyProperty());
    cancel.managedProperty().bind(cancel.visibleProperty());

    Label hint = new Label("Se detiene si la tarjeta falla, para no bloquear el PIN");
    hint.getStyleClass().add("muted-small");
    hint.setGraphic(Icons.icon(Icons.LOCK, 14, "icon-muted"));
    hint.setWrapText(true);

    VBox footer = new VBox(10, progress, counter, start, cancel, hint);
    footer.setAlignment(Pos.CENTER);
    footer.getStyleClass().add("side-footer");

    VBox panel = new VBox(scroll, footer);
    panel.getStyleClass().add("side-panel");
    panel.setPrefWidth(360);
    panel.setMinWidth(340);
    return panel;
  }

  private Node certificateStep() {
    BooleanBinding ready = sign.selectedKeyProperty().isNotNull();
    Label name = new Label();
    name.getStyleClass().add("strong");
    name.textProperty()
        .bind(
            sign.selectedKeyProperty()
                .map(key -> StampValues.displayName(key.subjectName()))
                .orElse(""));
    HBox selected = new HBox(10, Icons.icon(Icons.CARD, 22, "icon-success"), name);
    selected.setAlignment(Pos.CENTER_LEFT);
    selected.visibleProperty().bind(ready);
    selected.managedProperty().bind(ready);

    Button read = new Button("Leer tarjeta", Icons.icon(Icons.CARD, 18, "icon-on-accent"));
    read.getStyleClass().add("primary");
    read.setMaxWidth(Double.MAX_VALUE);
    read.setOnAction(event -> sign.readCard());
    read.disableProperty().bind(sign.busyProperty().or(model.busyProperty()));
    read.visibleProperty().bind(ready.not());
    read.managedProperty().bind(ready.not());
    Label error = new StatusLabel(sign.statusProperty());
    error
        .visibleProperty()
        .bind(sign.statusProperty().map(status -> status.kind() == Status.Kind.ERROR));
    error.managedProperty().bind(error.visibleProperty());
    return new StepCard(1, "Certificado", ready, selected, read, error);
  }

  private Node stampStep() {
    CheckBox visible = new CheckBox("Mostrar un sello visible");
    visible.selectedProperty().bindBidirectional(model.visibleStampProperty());

    Label template = new Label();
    template.getStyleClass().add("strong");
    template
        .textProperty()
        .bind(sign.templateProperty().map(value -> "Plantilla: " + value.name()));
    Button choose = new Button("Cambiar…");
    choose.getStyleClass().add("link-button");
    choose.setOnAction(event ->
        TemplateChooser.choose(
            getScene().getWindow(),
            templates,
            executor,
            sign.templateProperty()::set,
            model.statusProperty()));
    Button reset = new Button("Predeterminada");
    reset.getStyleClass().add("link-button");
    reset.setOnAction(event -> sign.templateProperty().set(templates.defaultTemplate()));

    Label where = new Label("Ubicación en la hoja");
    where.getStyleClass().add("muted");
    ToggleGroup anchors = new ToggleGroup();
    HBox positions =
        new HBox(
            8,
            anchorButton("Abajo a la derecha", 1, 1, Anchor.BOTTOM_RIGHT, anchors),
            anchorButton("Abajo a la izquierda", 0, 1, Anchor.BOTTOM_LEFT, anchors),
            anchorButton("Arriba a la derecha", 1, 0, Anchor.TOP_RIGHT, anchors),
            anchorButton("Arriba a la izquierda", 0, 0, Anchor.TOP_LEFT, anchors),
            anchorButton("Centrado", 0.5, 0.5, Anchor.CENTER, anchors));

    Label which = new Label("Página");
    which.getStyleClass().add("muted");
    ToggleGroup pages = new ToggleGroup();
    ToggleButton first = choice("Primera", pages);
    ToggleButton last = choice("Última", pages);
    (model.lastPageProperty().get() ? last : first).setSelected(true);
    pages
        .selectedToggleProperty()
        .addListener((observable, previous, next) -> {
          if (next == null) {
            previous.setSelected(true);
          } else {
            model.lastPageProperty().set(last.isSelected());
          }
        });
    HBox pageChoice = new HBox(first, last);
    pageChoice.getStyleClass().add("choice-group");

    Label tip =
        new Label(
            "La posición se adapta al tamaño de cada hoja: un sello abajo a la derecha queda abajo"
                + " a la derecha en carta, A4 u oficio.");
    tip.getStyleClass().add("tip");
    tip.setWrapText(true);

    TextField position = field("Cargo (aparece en el sello)", sign.positionProperty());
    VBox options =
        new VBox(
            10,
            new VBox(2, template, new HBox(4, choose, reset)),
            where,
            positions,
            which,
            pageChoice,
            tip,
            position);
    options.disableProperty().bind(model.visibleStampProperty().not());
    return new StepCard(2, "Sello", Bindings.isNotEmpty(model.entries()), visible, options);
  }

  private Node detailsStep() {
    TextField reason = field("Motivo (opcional)", sign.reasonProperty());
    TextField location = field("Lugar (opcional)", sign.locationProperty());

    Label saveTitle = new Label("Guardar los firmados en");
    saveTitle.getStyleClass().add("muted");
    Label folder = new Label();
    folder.getStyleClass().add("strong");
    folder.setWrapText(true);
    folder
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () ->
                    Optional.ofNullable(model.destinationProperty().get())
                        .or(() -> settings.getValue().outputFolder())
                        .map(path -> String.valueOf(path.toAbsolutePath()))
                        .orElse("La misma carpeta de cada original"),
                model.destinationProperty(),
                settings));
    Button chooseFolder =
        new Button("Elegir carpeta…", Icons.icon(Icons.FOLDER, 16, "icon-primary"));
    chooseFolder.setOnAction(event ->
        SaveDialogs.chooseFolder(
                getScene().getWindow(),
                "Carpeta para los documentos firmados",
                model.destinationProperty().get())
            .ifPresent(model.destinationProperty()::set));
    Button beside = new Button();
    beside
        .textProperty()
        .bind(
            settings
                .map(current -> current.outputFolder().isPresent())
                .map(fixed -> fixed ? "Usar la carpeta de Ajustes" : "Junto a cada original"));
    beside.getStyleClass().add("link-button");
    beside.setOnAction(event -> model.destinationProperty().set(null));
    beside.visibleProperty().bind(model.destinationProperty().isNotNull());
    beside.managedProperty().bind(beside.visibleProperty());

    return new StepCard(
        3,
        "Detalles y destino",
        sign.reasonProperty().isNotEmpty().or(sign.locationProperty().isNotEmpty()),
        reason,
        location,
        new VBox(4, saveTitle, folder, new HBox(6, chooseFolder, beside)));
  }

  private ToggleButton anchorButton(
      String text, double x, double y, Anchor anchor, ToggleGroup group) {
    ToggleButton button = new ToggleButton(null, Icons.pagePosition(x, y));
    button.getStyleClass().add("position-button");
    button.setToggleGroup(group);
    button.setTooltip(new Tooltip(text));
    button.setAccessibleText(text);
    button.setSelected(model.anchorProperty().get() == anchor);
    button
        .selectedProperty()
        .addListener((observable, previous, selected) -> {
          if (selected) {
            model.anchorProperty().set(anchor);
          } else if (group.getSelectedToggle() == null) {
            button.setSelected(true);
          }
        });
    return button;
  }

  private static ToggleButton choice(String text, ToggleGroup group) {
    ToggleButton button = new ToggleButton(text);
    button.setToggleGroup(group);
    button.getStyleClass().add("choice");
    return button;
  }

  private static TextField field(String prompt, StringProperty property) {
    TextField field = new TextField();
    field.setPromptText(prompt);
    field.setAccessibleText(prompt);
    field.textProperty().bindBidirectional(property);
    return field;
  }

  private static Region spacer() {
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    return spacer;
  }

  /** Fila de un documento: estado, nombre, carpeta o resultado y botón para quitarlo. */
  private final class EntryCell extends ListCell<Entry> {
    private Entry shown;
    private javafx.beans.InvalidationListener refresh;

    @Override
    protected void updateItem(Entry entry, boolean empty) {
      super.updateItem(entry, empty);
      setText(null);
      if (shown != null && refresh != null) {
        shown.stateProperty().removeListener(refresh);
        shown.detailProperty().removeListener(refresh);
      }
      shown = null;
      refresh = null;
      if (empty || entry == null) {
        setGraphic(null);
        return;
      }
      StackPane badge = new StackPane();
      badge.setMinSize(30, 30);
      badge.setMaxSize(30, 30);
      Label name = new Label(entry.name());
      name.getStyleClass().add("strong");
      Label detail = new Label();
      detail.getStyleClass().add("muted-small");
      detail.setWrapText(true);
      Label state = new Label();
      state.getStyleClass().add("state-chip");
      Button remove = new Button();
      remove.setGraphic(Icons.icon(Icons.CLOSE, 14, "icon-muted"));
      remove.getStyleClass().add("icon-button");
      remove.setAccessibleText("Quitar " + entry.name());
      remove.setTooltip(new Tooltip("Quitar del lote"));
      remove.setOnAction(event -> model.remove(entry));
      remove.visibleProperty().bind(model.busyProperty().not());

      Runnable update =
          () -> {
            EntryState current = entry.stateProperty().get();
            String style = current.name().toLowerCase(Locale.ROOT);
            badge.getStyleClass().setAll("entry-badge", "entry-" + style);
            badge
                .getChildren()
                .setAll(
                    switch (current) {
                      case PENDING -> Icons.icon(Icons.DOCUMENT, 16, "icon-muted");
                      case SIGNING -> spinner();
                      case SIGNED -> Icons.icon(Icons.CHECK, 16, "icon-on-accent");
                      case FAILED -> Icons.icon(Icons.CLOSE, 16, "icon-on-accent");
                    });
            state.setText(current.description());
            state.getStyleClass().setAll("state-chip", "state-" + style);
            String text = entry.detailProperty().get();
            detail.setText(
                text.isEmpty()
                    ? Optional.ofNullable(entry.path().toAbsolutePath().getParent())
                        .map(String::valueOf)
                        .orElse("")
                    : (current == EntryState.SIGNED ? "Guardado como " : "") + text);
          };
      shown = entry;
      refresh = observable -> update.run();
      entry.stateProperty().addListener(refresh);
      entry.detailProperty().addListener(refresh);
      update.run();

      VBox texts = new VBox(2, name, detail);
      HBox.setHgrow(texts, Priority.ALWAYS);
      HBox row = new HBox(12, badge, texts, state, remove);
      row.setAlignment(Pos.CENTER_LEFT);
      row.getStyleClass().add("entry-row");
      setGraphic(row);
    }

    private static Node spinner() {
      ProgressIndicator indicator = new ProgressIndicator();
      indicator.setMaxSize(18, 18);
      return indicator;
    }
  }
}
