package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.viewmodel.Status;
import io.github.keynercm.firmador.ui.viewmodel.TemplateEditorViewModel;
import io.github.keynercm.firmador.ui.viewmodel.TemplateEditorViewModel.ElementModel;
import io.github.keynercm.firmador.ui.viewmodel.TemplateEditorViewModel.Kind;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import javafx.util.converter.DoubleStringConverter;

/**
 * Editor de plantillas: lista de plantillas guardadas, vista previa grande donde los elementos se
 * eligen, arrastran y redimensionan, y propiedades del elemento elegido.
 */
final class TemplateEditorView extends HBox {

  /** Escala máxima de la vista previa (puntos a píxeles). */
  private static final double MAX_PREVIEW_SCALE = 3.0;

  private final TemplateEditorViewModel model;
  private final Pane stage = new Pane();
  private final ImageView preview = new ImageView();
  private final List<Region> boxes = new ArrayList<>();
  private final PauseTransition redraw = new PauseTransition(Duration.millis(120));
  private final List<Runnable> unbindSelected = new ArrayList<>();
  private final InvalidationListener changed;
  private Label problemLabel = new Label();
  private double scale = MAX_PREVIEW_SCALE;

  TemplateEditorView(TemplateEditorViewModel model, Consumer<StampTemplate> useForSigning) {
    this.model = model;
    getStyleClass().add("template-editor");
    this.changed = observable -> scheduleRedraw();
    redraw.setOnFinished(event -> redrawNow());

    Node library = library();
    Node center = center(useForSigning);
    HBox.setHgrow(center, Priority.ALWAYS);
    getChildren().addAll(library, center, properties());

    model.elements().addListener((ListChangeListener<ElementModel>) change -> watchElements());
    model.widthProperty().addListener(changed);
    model.heightProperty().addListener(changed);
    model.selectedProperty().addListener(observable -> scheduleRedraw());
    watchElements();
    model.refresh();
  }

  // Columna izquierda: plantillas guardadas.

  private Node library() {
    Label title = new Label(tr("Mis plantillas"));
    title.getStyleClass().add("section-title");
    ListView<StampTemplate> list = new ListView<>(model.saved());
    list.getStyleClass().add("template-list");
    list.setPlaceholder(new Label(tr("Todavía no hay plantillas guardadas")));
    list.setCellFactory(view ->
        new ListCell<>() {
          @Override
          protected void updateItem(StampTemplate item, boolean empty) {
            super.updateItem(item, empty);
            setText(
                empty || item == null
                    ? null
                    : item.name()
                        + String.format(
                            Locale.ROOT, "  ·  %.0f × %.0f", item.width(), item.height()));
          }
        });
    list.getSelectionModel()
        .selectedItemProperty()
        .addListener((observable, previous, next) -> {
          if (next != null) {
            model.edit(next);
          }
        });
    VBox.setVgrow(list, Priority.ALWAYS);

    Button create = new Button(tr("Nueva"), Icons.icon(Icons.STAMP, 14, "icon-primary"));
    create.setOnAction(event -> {
      list.getSelectionModel().clearSelection();
      model.newTemplate();
    });
    Button duplicate = new Button(tr("Duplicar"));
    duplicate.setOnAction(event ->
        Optional.ofNullable(list.getSelectionModel().getSelectedItem())
            .ifPresent(model::duplicate));
    Button delete = new Button(tr("Borrar"));
    delete.getStyleClass().add("danger-link");
    delete.setOnAction(event ->
        Optional.ofNullable(list.getSelectionModel().getSelectedItem()).ifPresent(model::delete));
    duplicate.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
    delete.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
    Button importButton = new Button(tr("Importar…"), Icons.icon(Icons.UPLOAD, 14, "icon-primary"));
    importButton.setOnAction(event -> chooseJson(false).ifPresent(model::importFrom));

    for (Button button : new Button[] {create, duplicate, delete, importButton}) {
      button.setMinWidth(Region.USE_PREF_SIZE);
    }
    VBox column = new VBox(10, title, list, new HBox(6, create, duplicate, delete), importButton);
    column.setPadding(new Insets(18));
    column.setPrefWidth(290);
    column.setMinWidth(270);
    column.getStyleClass().add("template-library");
    return column;
  }

  // Centro: nombre, acciones y vista previa.

  private Node center(Consumer<StampTemplate> useForSigning) {
    TextField name = new TextField();
    name.setPromptText(tr("Nombre de la plantilla"));
    name.setAccessibleText(tr("Nombre de la plantilla"));
    name.textProperty().bindBidirectional(model.nameProperty());
    name.textProperty().addListener(observable -> model.markDirty());
    name.getStyleClass().add("template-name");
    HBox.setHgrow(name, Priority.ALWAYS);

    Button export = new Button(tr("Exportar…"), Icons.icon(Icons.DOWNLOAD, 14, "icon-primary"));
    export.setOnAction(event -> chooseJson(true).ifPresent(model::exportTo));
    Button use = new Button(tr("Usar para firmar"), Icons.icon(Icons.PEN, 14, "icon-primary"));
    use.setTooltip(new Tooltip(tr("Usa esta plantilla en Firmar y en Lote")));
    use.setOnAction(event -> {
      try {
        useForSigning.accept(model.toTemplate());
      } catch (IllegalArgumentException e) {
        model.statusProperty().set(new Status(Status.Kind.ERROR, e.getMessage()));
      }
    });
    Button save = new Button(tr("Guardar"), Icons.icon(Icons.CHECK, 14, "icon-on-accent"));
    save.getStyleClass().add("primary");
    // Solo la pantalla visible tiene botón predeterminado: las seis comparten la ventana y Enter
    // dispararía el de otra.
    save.defaultButtonProperty().bind(visibleProperty());
    save.disableProperty().bind(model.canSaveBinding().not());
    save.setOnAction(event -> model.save());
    HBox header = new HBox(8, name, export, use, save);
    header.setAlignment(Pos.CENTER_LEFT);

    StatusLabel status = new StatusLabel(model.statusProperty());
    status.setMaxWidth(Double.MAX_VALUE);
    Label unsaved = new Label(tr("Cambios sin guardar"));
    unsaved.getStyleClass().add("muted-small");
    unsaved.visibleProperty().bind(model.dirtyProperty());

    preview.setSmooth(true);
    preview.setMouseTransparent(true);
    stage.getStyleClass().add("template-stage");
    stage.getChildren().add(preview);
    StackPane frame = new StackPane(stage);
    frame.getStyleClass().add("template-frame");
    frame.setMinHeight(260);
    VBox.setVgrow(frame, Priority.ALWAYS);
    frame.widthProperty().addListener(observable -> scheduleRedraw());
    frame.heightProperty().addListener(observable -> scheduleRedraw());
    stage.setOnMousePressed(event -> model.selectedProperty().set(null));

    Label problem = new Label();
    problem.getStyleClass().add("change-warning");
    problem.setWrapText(true);
    problem.managedProperty().bind(problem.visibleProperty());
    problemLabel = problem;

    Label variables =
        new Label(
            tr(
                "Variables para los textos: %s. Se completan con los datos del certificado al"
                    + " firmar.",
                String.join(
                    " ",
                    StampValues.VARIABLES.stream().sorted().map(v -> "{" + v + "}").toList())));
    variables.getStyleClass().add("tip");
    variables.setWrapText(true);

    VBox column = new VBox(12, header, new HBox(10, status, unsaved), frame, problem, variables);
    column.setPadding(new Insets(18, 18, 18, 0));
    return column;
  }

  // Columna derecha: tamaño del sello, elementos y propiedades.

  private Node properties() {
    Label sizeTitle = new Label(tr("Sello"));
    sizeTitle.getStyleClass().add("step-title");
    GridPane size = new GridPane(8, 8);
    addLabeled(size, 0, tr("Ancho (pt)"), numberField(model.widthProperty(), null));
    addLabeled(size, 1, tr("Alto (pt)"), numberField(model.heightProperty(), null));

    Label elementsTitle = new Label(tr("Elementos"));
    elementsTitle.getStyleClass().add("step-title");
    ListView<ElementModel> list = new ListView<>(model.elements());
    list.setPrefHeight(150);
    list.setCellFactory(view ->
        new ListCell<>() {
          @Override
          protected void updateItem(ElementModel item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.label());
          }
        });
    model
        .selectedProperty()
        .addListener((observable, previous, next) -> list.getSelectionModel().select(next));
    list.getSelectionModel()
        .selectedItemProperty()
        .addListener((observable, previous, next) -> {
          if (next != null && next != model.selectedProperty().get()) {
            model.selectedProperty().set(next);
          }
        });

    Button addText = new Button(tr("Texto"));
    addText.setOnAction(event -> model.addText());
    Button addImage = new Button(tr("Imagen…"));
    addImage.setOnAction(event -> chooseImage().ifPresent(model::addImage));
    Button addRule = new Button(tr("Línea"));
    addRule.setOnAction(event -> model.addRule());
    Button copy = new Button(tr("Duplicar"));
    copy.setOnAction(event -> model.duplicateSelected());
    Button remove = new Button(tr("Quitar"));
    remove.getStyleClass().add("danger-link");
    remove.setOnAction(event -> model.removeSelected());
    copy.disableProperty().bind(model.selectedProperty().isNull());
    remove.disableProperty().bind(model.selectedProperty().isNull());

    VBox selectedBox = new VBox(8);
    model
        .selectedProperty()
        .addListener((observable, previous, next) -> fillProperties(selectedBox, next));
    fillProperties(selectedBox, model.selectedProperty().get());

    VBox column =
        new VBox(
            12,
            sizeTitle,
            size,
            new Region(),
            elementsTitle,
            new HBox(6, addText, addImage, addRule),
            list,
            new HBox(6, copy, remove),
            selectedBox);
    column.setPadding(new Insets(18));
    column.getStyleClass().add("side-panel");
    ScrollPane scroll = new ScrollPane(column);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("side-scroll");
    scroll.setPrefWidth(330);
    scroll.setMinWidth(310);
    return scroll;
  }

  private void fillProperties(VBox box, ElementModel element) {
    unbindSelected.forEach(Runnable::run);
    unbindSelected.clear();
    box.getChildren().clear();
    if (element == null) {
      Label hint = new Label(tr("Elija un elemento en la vista previa o en la lista."));
      hint.getStyleClass().add("muted");
      hint.setWrapText(true);
      box.getChildren().add(hint);
      return;
    }
    Label title = new Label(element.kind().description());
    title.getStyleClass().add("step-title");
    GridPane grid = new GridPane(8, 8);
    int row = 0;
    if (element.kind() == Kind.TEXT) {
      TextField text = new TextField();
      text.setAccessibleText(tr("Texto del elemento"));
      text.textProperty().bindBidirectional(element.textProperty());
      unbindSelected.add(() -> text.textProperty().unbindBidirectional(element.textProperty()));
      text.textProperty().addListener(observable -> model.markDirty());
      addLabeled(grid, row++, tr("Texto"), text);
      addLabeled(grid, row++, tr("Tamaño (pt)"), numberField(element.fontSizeProperty(), element));
      CheckBox bold = new CheckBox(tr("Negrita"));
      bold.selectedProperty().bindBidirectional(element.boldProperty());
      unbindSelected.add(() -> bold.selectedProperty().unbindBidirectional(element.boldProperty()));
      bold.selectedProperty().addListener(observable -> model.markDirty());
      grid.addRow(row++, new Region(), bold);
    }
    if (element.kind() != Kind.IMAGE) {
      addLabeled(grid, row++, tr("Color"), colorPicker(element));
    }
    addLabeled(grid, row++, tr("X (pt)"), numberField(element.xProperty(), element));
    addLabeled(grid, row++, tr("Y (pt)"), numberField(element.yProperty(), element));
    addLabeled(grid, row++, tr("Ancho (pt)"), numberField(element.widthProperty(), element));
    addLabeled(grid, row, tr("Alto (pt)"), numberField(element.heightProperty(), element));
    box.getChildren().addAll(title, grid);
  }

  private ColorPicker colorPicker(ElementModel element) {
    ColorPicker picker = new ColorPicker(parseColor(element.colorProperty().get()));
    picker.getStyleClass().add("button");
    picker.setOnAction(event -> {
      element.colorProperty().set(toHex(picker.getValue()));
      model.markDirty();
    });
    return picker;
  }

  private TextField numberField(DoubleProperty property, ElementModel owner) {
    TextField field = new TextField();
    field.setPrefColumnCount(6);
    TextFormatter<Double> formatter =
        new TextFormatter<>(
            new DoubleStringConverter(),
            property.get(),
            change -> change.getControlNewText().matches("\\d{0,4}(\\.\\d{0,2})?") ? change : null);
    field.setTextFormatter(formatter);
    ObjectProperty<Double> boxed = property.asObject();
    formatter.valueProperty().bindBidirectional(boxed);
    if (owner != null) {
      unbindSelected.add(() -> formatter.valueProperty().unbindBidirectional(boxed));
    }
    formatter.valueProperty().addListener(observable -> model.markDirty());
    return field;
  }

  // Vista previa.

  private void watchElements() {
    for (ElementModel element : model.elements()) {
      for (Observable property :
          new Observable[] {
            element.xProperty(),
            element.yProperty(),
            element.widthProperty(),
            element.heightProperty(),
            element.textProperty(),
            element.fontSizeProperty(),
            element.boldProperty(),
            element.colorProperty(),
            element.imageProperty()
          }) {
        property.removeListener(changed);
        property.addListener(changed);
      }
    }
    scheduleRedraw();
  }

  private void scheduleRedraw() {
    redraw.playFromStart();
  }

  private void redrawNow() {
    Region frame = (Region) stage.getParent();
    double width = model.widthProperty().get();
    double height = model.heightProperty().get();
    if (frame == null || width <= 0 || height <= 0) {
      return;
    }
    scale =
        Math.max(
            0.5,
            Math.min(
                MAX_PREVIEW_SCALE,
                Math.min((frame.getWidth() - 48) / width, (frame.getHeight() - 48) / height)));
    stage.setPrefSize(width * scale, height * scale);
    stage.setMinSize(width * scale, height * scale);
    stage.setMaxSize(width * scale, height * scale);
    Optional<RenderedStamp> rendered = model.renderPreview();
    preview.setImage(
        rendered.map(stamp -> new Image(new ByteArrayInputStream(stamp.png()))).orElse(null));
    preview.setFitWidth(width * scale);
    preview.setFitHeight(height * scale);
    Optional<String> problem = model.validationProblem();
    problemLabel.setText(problem.map(text -> tr("No es válida todavía: %s", text)).orElse(""));
    problemLabel.setVisible(problem.isPresent());
    drawBoxes();
  }

  private void drawBoxes() {
    stage.getChildren().removeAll(boxes);
    boxes.clear();
    for (ElementModel element : model.elements()) {
      Region box = new Region();
      box.getStyleClass().add("element-box");
      if (element == model.selectedProperty().get()) {
        box.getStyleClass().add("element-selected");
      }
      box.setCursor(Cursor.MOVE);
      box.relocate(element.xProperty().get() * scale, element.yProperty().get() * scale);
      box.setPrefSize(
          element.widthProperty().get() * scale, element.heightProperty().get() * scale);
      box.resize(element.widthProperty().get() * scale, element.heightProperty().get() * scale);
      installDrag(box, element);
      boxes.add(box);
    }
    stage.getChildren().addAll(boxes);
    ElementModel selected = model.selectedProperty().get();
    if (selected != null) {
      Region handle = new Region();
      handle.getStyleClass().add("stamp-handle");
      handle.setCursor(Cursor.SE_RESIZE);
      handle.resize(12, 12);
      handle.relocate(
          (selected.xProperty().get() + selected.widthProperty().get()) * scale - 6,
          (selected.yProperty().get() + selected.heightProperty().get()) * scale - 6);
      handle.setOnMousePressed(javafx.event.Event::consume);
      handle.setOnMouseDragged(event -> {
        Point2D local = stage.sceneToLocal(event.getSceneX(), event.getSceneY());
        model.resizeElement(
            selected,
            local.getX() / scale - selected.xProperty().get(),
            local.getY() / scale - selected.yProperty().get());
        event.consume();
      });
      boxes.add(handle);
      stage.getChildren().add(handle);
    }
  }

  private void installDrag(Region box, ElementModel element) {
    double[] grab = new double[2];
    box.setOnMousePressed(event -> {
      model.selectedProperty().set(element);
      Point2D local = stage.sceneToLocal(event.getSceneX(), event.getSceneY());
      grab[0] = local.getX() / scale - element.xProperty().get();
      grab[1] = local.getY() / scale - element.yProperty().get();
      event.consume();
    });
    box.setOnMouseDragged(event -> {
      Point2D local = stage.sceneToLocal(event.getSceneX(), event.getSceneY());
      model.moveElement(element, local.getX() / scale - grab[0], local.getY() / scale - grab[1]);
      event.consume();
    });
  }

  // Diálogos y utilidades.

  private Optional<java.nio.file.Path> chooseJson(boolean save) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(save ? tr("Exportar plantilla") : tr("Importar plantilla"));
    chooser
        .getExtensionFilters()
        .add(new FileChooser.ExtensionFilter(tr("Plantillas de sello"), "*.json"));
    if (save) {
      chooser.setInitialFileName(model.nameProperty().get() + ".json");
    }
    File file =
        save
            ? chooser.showSaveDialog(getScene().getWindow())
            : chooser.showOpenDialog(getScene().getWindow());
    return Optional.ofNullable(file).map(File::toPath);
  }

  private Optional<java.nio.file.Path> chooseImage() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(tr("Elegir imagen (logo o firma escaneada)"));
    chooser
        .getExtensionFilters()
        .add(
            new FileChooser.ExtensionFilter(tr("Imágenes PNG o JPEG"), "*.png", "*.jpg", "*.jpeg"));
    return Optional.ofNullable(chooser.showOpenDialog(getScene().getWindow())).map(File::toPath);
  }

  /**
   * Agrega una fila con su etiqueta unida al control: un lector de pantalla lee la etiqueta al
   * llegar al campo.
   */
  private static void addLabeled(GridPane grid, int row, String text, Control control) {
    Label label = label(text);
    label.setLabelFor(control);
    control.setAccessibleText(text);
    grid.addRow(row, label, control);
  }

  private static Label label(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("detail-label");
    return label;
  }

  private static Color parseColor(String hex) {
    try {
      return Color.web(hex);
    } catch (IllegalArgumentException e) {
      return Color.BLACK;
    }
  }

  static String toHex(Color color) {
    return String.format(
        Locale.ROOT,
        "#%02X%02X%02X",
        Math.round(color.getRed() * 255),
        Math.round(color.getGreen() * 255),
        Math.round(color.getBlue() * 255));
  }
}
