package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/** Pantalla de firma: visor del documento con el sello arrastrable y panel de opciones. */
final class SignView extends BorderPane {

  private static final DateTimeFormatter EXPIRY =
      DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT).withZone(ZoneId.systemDefault());

  private static final double PAGE_PADDING = 24;

  private final SignViewModel model;
  private final PdfPreview preview;
  private final TemplateCatalog templates;
  private final UiExecutor executor;

  private final ImageView page = new ImageView();
  private final ImageView stamp = new ImageView();
  private final Pane pageLayer = new Pane();
  private final ComboBox<Integer> zoom = new ComboBox<>();
  private final ScrollPane scroll = new ScrollPane();
  private double dragOffsetX;
  private double dragOffsetY;

  SignView(
      SignViewModel model,
      PdfPreview preview,
      TemplateCatalog templates,
      UiExecutor executor,
      Consumer<String> openUri) {
    this.model = model;
    this.preview = preview;
    this.templates = templates;
    this.executor = executor;
    getStyleClass().add("sign-view");

    DropZone dropZone = new DropZone("Firme un documento", model::openDocument);
    StackPane viewer = buildViewer();
    StackPane center = new StackPane(dropZone, viewer);
    viewer.visibleProperty().bind(model.documentProperty().isNotNull());
    dropZone.visibleProperty().bind(model.documentProperty().isNull());

    setTop(buildToolbar(dropZone));
    setCenter(center);
    setRight(buildPanel(openUri));

    Observable[] pageInputs = {
      model.documentProperty(), model.currentPageProperty(), zoom.valueProperty()
    };
    for (Observable input : pageInputs) {
      input.addListener(observable -> renderPage());
    }
    Observable[] stampInputs = {
      model.selectedKeyProperty(),
      model.templateProperty(),
      model.positionProperty(),
      model.reasonProperty(),
      model.locationProperty(),
      model.stampWidthProperty(),
      model.documentProperty()
    };
    for (Observable input : stampInputs) {
      input.addListener(observable -> renderStamp());
    }
  }

  private HBox buildToolbar(DropZone dropZone) {
    Button open = new Button("Abrir…");
    open.setOnAction(event -> dropZone.choosePdf(model::openDocument));

    Button previous = new Button("◀");
    previous.setTooltip(new Tooltip("Página anterior"));
    previous.setAccessibleText("Página anterior");
    previous.setOnAction(
        event -> model.currentPageProperty().set(model.currentPageProperty().get() - 1));
    previous.disableProperty().bind(model.currentPageProperty().lessThanOrEqualTo(1));

    Button next = new Button("▶");
    next.setTooltip(new Tooltip("Página siguiente"));
    next.setAccessibleText("Página siguiente");
    next.setOnAction(
        event -> model.currentPageProperty().set(model.currentPageProperty().get() + 1));
    next.disableProperty()
        .bind(model.currentPageProperty().greaterThanOrEqualTo(Bindings.size(model.pages())));

    Label pageLabel = new Label();
    pageLabel
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () ->
                    model.pages().isEmpty()
                        ? ""
                        : "Página "
                            + model.currentPageProperty().get()
                            + " de "
                            + model.pages().size(),
                model.currentPageProperty(),
                model.pages()));

    zoom.getItems().setAll(50, 75, 100, 125, 150, 200);
    zoom.setValue(100);
    zoom.setAccessibleText("Zoom");
    zoom.setButtonCell(zoomCell());
    zoom.setCellFactory(list -> zoomCell());

    // El sello empieza en la última página; se indica dónde está para que no se pierda de vista.
    Label stampLocation = new Label();
    stampLocation.getStyleClass().add("stamp-chip");
    stampLocation
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () -> "Sello en la página " + model.stampPageProperty().get(),
                model.stampPageProperty()));
    stampLocation
        .visibleProperty()
        .bind(model.documentProperty().isNotNull().and(model.visibleStampProperty()));
    stampLocation.managedProperty().bind(stampLocation.visibleProperty());

    Button goToStamp = new Button("Ir al sello");
    goToStamp.setOnAction(event -> goToStamp());
    goToStamp
        .visibleProperty()
        .bind(
            stampLocation
                .visibleProperty()
                .and(model.stampPageProperty().isNotEqualTo(model.currentPageProperty())));
    goToStamp.managedProperty().bind(goToStamp.visibleProperty());

    Button stampHere = new Button("Llevar el sello a esta página");
    stampHere.setOnAction(event -> model.moveStampToPage(model.currentPageProperty().get()));
    stampHere.visibleProperty().bind(goToStamp.visibleProperty());
    stampHere.managedProperty().bind(stampHere.visibleProperty());

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    HBox toolbar =
        new HBox(
            8,
            open,
            verticalSeparator(),
            previous,
            pageLabel,
            next,
            verticalSeparator(),
            zoom,
            spacer,
            stampLocation,
            goToStamp,
            stampHere);
    toolbar.setAlignment(Pos.CENTER_LEFT);
    toolbar.setPadding(new Insets(8, 12, 8, 12));
    toolbar.getStyleClass().add("toolbar");
    toolbar.disableProperty().bind(model.busyProperty());
    return toolbar;
  }

  /** Muestra la página del sello y desplaza la vista para que el sello quede a la vista. */
  void goToStamp() {
    model.currentPageProperty().set(model.stampPageProperty().get());
    scroll.layout();
    double viewport = scroll.getViewportBounds().getHeight();
    double content = scroll.getContent().getBoundsInLocal().getHeight();
    if (content <= viewport) {
      return;
    }
    double stampCenter =
        PAGE_PADDING + (model.stampYProperty().get() + model.stampHeight() / 2) * scale();
    double target = (stampCenter - viewport / 2) / (content - viewport);
    scroll.setVvalue(Math.max(0, Math.min(1, target)));
  }

  private static Separator verticalSeparator() {
    return new Separator(javafx.geometry.Orientation.VERTICAL);
  }

  private static ListCell<Integer> zoomCell() {
    return new ListCell<>() {
      @Override
      protected void updateItem(Integer value, boolean empty) {
        super.updateItem(value, empty);
        setText(empty || value == null ? null : value + " %");
      }
    };
  }

  private StackPane buildViewer() {
    page.setPreserveRatio(true);
    page.getStyleClass().add("page");
    stamp.setPreserveRatio(true);
    stamp.setCursor(Cursor.MOVE);
    stamp.getStyleClass().add("stamp-overlay");
    stamp.setAccessibleText("Sello de la firma; arrástrelo para moverlo");
    stamp
        .visibleProperty()
        .bind(
            model
                .visibleStampProperty()
                .and(model.stampPageProperty().isEqualTo(model.currentPageProperty())));
    Tooltip.install(stamp, new Tooltip("Arrastre el sello para ubicarlo"));

    stamp.setOnMousePressed(event -> {
      dragOffsetX = event.getX();
      dragOffsetY = event.getY();
    });
    stamp.setOnMouseDragged(event -> {
      double x = stamp.getLayoutX() + event.getX() - dragOffsetX;
      double y = stamp.getLayoutY() + event.getY() - dragOffsetY;
      model.moveStamp(x / scale(), y / scale());
    });
    stamp
        .layoutXProperty()
        .bind(
            model
                .stampXProperty()
                .multiply(Bindings.createDoubleBinding(this::scale, zoom.valueProperty())));
    stamp
        .layoutYProperty()
        .bind(
            model
                .stampYProperty()
                .multiply(Bindings.createDoubleBinding(this::scale, zoom.valueProperty())));
    stamp
        .fitWidthProperty()
        .bind(
            model
                .stampWidthProperty()
                .multiply(Bindings.createDoubleBinding(this::scale, zoom.valueProperty())));

    pageLayer.getChildren().addAll(page, stamp);
    pageLayer.getStyleClass().add("page-layer");
    StackPane wrapper = new StackPane(pageLayer);
    wrapper.setPadding(new Insets(PAGE_PADDING));
    scroll.setContent(wrapper);
    scroll.setFitToWidth(true);
    scroll.setFitToHeight(true);
    scroll.getStyleClass().add("viewer");
    StackPane viewer = new StackPane(scroll);
    pageLayer.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    return viewer;
  }

  private VBox buildPanel(Consumer<String> openUri) {
    Label certificateTitle = section("Certificado");
    ComboBox<SigningKey> keys = new ComboBox<>(model.keys());
    keys.valueProperty().bindBidirectional(model.selectedKeyProperty());
    keys.setMaxWidth(Double.MAX_VALUE);
    keys.setPromptText("Lea la tarjeta");
    keys.setCellFactory(list -> keyCell());
    keys.setButtonCell(keyCell());
    Button readCard = new Button("Leer tarjeta");
    readCard.setMaxWidth(Double.MAX_VALUE);
    readCard.setOnAction(event -> model.readCard());

    Label stampTitle = section("Sello visible");
    CheckBox visible = new CheckBox("Mostrar sello en el documento");
    visible.selectedProperty().bindBidirectional(model.visibleStampProperty());
    Label templateName = new Label();
    templateName
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () -> "Plantilla: " + model.templateProperty().get().name(),
                model.templateProperty()));
    Button chooseTemplate = new Button("Cambiar…");
    chooseTemplate.setOnAction(event -> chooseTemplate());
    Button defaultTemplate = new Button("Predeterminada");
    defaultTemplate.setOnAction(event -> model.templateProperty().set(templates.defaultTemplate()));
    HBox templateButtons = new HBox(6, chooseTemplate, defaultTemplate);
    Slider width = new Slider(60, 420, model.stampWidthProperty().get());
    width.valueProperty().bindBidirectional(model.stampWidthProperty());
    width.setAccessibleText("Ancho del sello");
    Label widthLabel = new Label("Tamaño del sello");
    VBox stampOptions = new VBox(8, templateName, templateButtons, widthLabel, width);
    stampOptions.disableProperty().bind(model.visibleStampProperty().not());
    VBox stampBox = new VBox(8, visible, stampOptions);

    Label detailsTitle = section("Datos de la firma");
    TextField position = field("Cargo (opcional)", model.positionProperty());
    TextField reason = field("Motivo (opcional)", model.reasonProperty());
    TextField location = field("Lugar (opcional)", model.locationProperty());

    Button sign = new Button("_Firmar documento");
    sign.getStyleClass().add("primary");
    sign.setMaxWidth(Double.MAX_VALUE);
    sign.setDefaultButton(true);
    sign.disableProperty().bind(model.canSignBinding().not());
    sign.setOnAction(event -> model.sign());

    StatusLabel status = new StatusLabel(model.statusProperty());
    Hyperlink openFolder = new Hyperlink("Abrir la carpeta del documento firmado");
    openFolder.visibleProperty().bind(model.lastSignedProperty().isNotNull());
    openFolder.managedProperty().bind(openFolder.visibleProperty());
    openFolder.setOnAction(event -> {
      Path signed = model.lastSignedProperty().get();
      Path folder = signed.toAbsolutePath().getParent();
      if (folder != null) {
        openUri.accept(folder.toUri().toString());
      }
    });

    VBox panel =
        new VBox(
            10,
            certificateTitle,
            keys,
            readCard,
            new Separator(),
            stampTitle,
            stampBox,
            new Separator(),
            detailsTitle,
            position,
            reason,
            location,
            new Separator(),
            sign,
            status,
            openFolder);
    panel.setPadding(new Insets(16));
    panel.setPrefWidth(320);
    panel.getStyleClass().add("side-panel");
    keys.disableProperty().bind(model.busyProperty());
    readCard.disableProperty().bind(model.busyProperty());
    return panel;
  }

  private void chooseTemplate() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Elegir plantilla de sello");
    chooser
        .getExtensionFilters()
        .add(new FileChooser.ExtensionFilter("Plantillas de sello", "*.json"));
    File file = chooser.showOpenDialog(getScene().getWindow());
    if (file == null) {
      return;
    }
    executor.run(
        () -> templates.load(file.toPath()),
        model.templateProperty()::set,
        error ->
            model
                .statusProperty()
                .set(
                    new io.github.keynercm.firmador.ui.viewmodel.Status(
                        io.github.keynercm.firmador.ui.viewmodel.Status.Kind.ERROR,
                        "No se pudo cargar la plantilla: " + error.getMessage())));
  }

  private void renderPage() {
    PdfDocument document = model.documentProperty().get();
    if (document == null || zoom.getValue() == null) {
      page.setImage(null);
      return;
    }
    int pageNumber = model.currentPageProperty().get();
    double scale = scale();
    executor.run(
        () -> preview.renderPage(document, pageNumber, scale),
        (PageImage image) -> {
          page.setImage(new Image(new ByteArrayInputStream(image.png())));
          page.setFitWidth(image.widthPixels());
          renderStamp();
        },
        error -> page.setImage(null));
  }

  private void renderStamp() {
    if (model.documentProperty().get() == null) {
      stamp.setImage(null);
      return;
    }
    executor.run(
        model::renderStampPreview,
        (RenderedStamp rendered) ->
            stamp.setImage(new Image(new ByteArrayInputStream(rendered.png()))),
        error -> stamp.setImage(null));
  }

  private double scale() {
    Integer percent = zoom.getValue();
    return percent == null ? 1.0 : percent / 100.0;
  }

  private static Label section(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("section-title");
    return label;
  }

  private static TextField field(String prompt, javafx.beans.property.StringProperty property) {
    TextField field = new TextField();
    field.setPromptText(prompt);
    field.setAccessibleText(prompt);
    field.textProperty().bindBidirectional(property);
    return field;
  }

  private static ListCell<SigningKey> keyCell() {
    return new ListCell<>() {
      @Override
      protected void updateItem(SigningKey key, boolean empty) {
        super.updateItem(key, empty);
        setText(
            empty || key == null
                ? null
                : StampValues.displayName(key.subjectName())
                    + " · vence "
                    + EXPIRY.format(key.notAfter()));
      }
    };
  }
}
