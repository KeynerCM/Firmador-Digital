package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel.StampCorner;
import io.github.keynercm.firmador.ui.viewmodel.Status;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Pantalla de firma: miniaturas, documento completo con el sello arrastrable y panel guiado en
 * cuatro pasos (documento, certificado, sello y detalles) con el botón de firma siempre a la vista.
 */
final class SignView extends StackPane {

  private final SignViewModel model;
  private final TemplateOptions templates;
  private final UiExecutor executor;
  private final DocumentCanvas canvas;

  SignView(
      SignViewModel model,
      PdfPreview preview,
      TemplateOptions templates,
      Node recent,
      UiExecutor executor,
      Consumer<String> openUri,
      Consumer<Path> validate) {
    this.model = model;
    this.templates = templates;
    this.executor = executor;
    this.canvas = new DocumentCanvas(model, preview, executor);
    getStyleClass().add("sign-view");

    // Inicio: banda índigo con el título y, debajo, la zona para soltar, la tarjeta y los
    // recientes.
    WaveBand band = new WaveBand(tr("Firme un documento PDF"));
    DropZone drop =
        new DropZone(
            null,
            tr(
                "Arrastre el archivo aquí o elíjalo desde su equipo. Después lea su tarjeta,"
                    + " ubique el sello y firme."),
            model::openDocument);
    Label card = new Label();
    card.getStyleClass().add("home-card-status");
    card.setGraphic(Icons.icon(Icons.CARD, 16, "icon-muted"));
    card.textProperty().bind(MainView.cardText(model));
    drop.addBelow(card);
    drop.addBelow(recent);
    VBox.setVgrow(drop, Priority.ALWAYS);
    VBox empty = new VBox(band, drop);
    empty.getStyleClass().add("home");
    empty.visibleProperty().bind(model.documentProperty().isNull());

    PageThumbnails thumbnails = new PageThumbnails(model, preview, executor, canvas::scrollToPage);
    Node zoomBar = zoomBar();
    StackPane documentArea = new StackPane(canvas, zoomBar);
    StackPane.setAlignment(zoomBar, Pos.BOTTOM_CENTER);
    HBox.setHgrow(documentArea, Priority.ALWAYS);
    HBox workspace = new HBox(thumbnails, documentArea, sidePanel());
    workspace.visibleProperty().bind(model.documentProperty().isNotNull());

    getChildren()
        .addAll(empty, workspace, Overlays.busy(model), Overlays.success(model, openUri, validate));
  }

  /** Muestra la página del sello y lo centra en la vista. */
  void goToStamp() {
    canvas.scrollToPage(model.stampPageProperty().get());
    canvas.layout();
    canvas.scrollToStamp();
  }

  private Node zoomBar() {
    Button out = new Button("−");
    out.setAccessibleText(tr("Alejar"));
    out.setTooltip(
        new Tooltip(tr("Alejar (Ctrl −, Ctrl + rueda o pellizcando en el panel táctil)")));
    out.setOnAction(event -> canvas.zoomBy(1 / 1.2));
    Button in = new Button("+");
    in.setAccessibleText(tr("Acercar"));
    in.setTooltip(new Tooltip(tr("Acercar (Ctrl +, Ctrl + rueda o separando los dedos)")));
    in.setOnAction(event -> canvas.zoomBy(1.2));
    Label percent = new Label();
    percent.getStyleClass().add("zoom-label");
    percent
        .textProperty()
        .bind(canvas.scaleProperty().map(scale -> Math.round(scale.doubleValue() * 100) + " %"));
    Button fit = new Button(tr("Ajustar"));
    fit.setTooltip(new Tooltip(tr("Ajustar al ancho de la ventana (Ctrl 0)")));
    fit.setOnAction(event -> canvas.fitWidth());
    Label page = new Label();
    page.getStyleClass().add("zoom-label");
    page.textProperty()
        .bind(
            Bindings.createStringBinding(
                () ->
                    tr("Página %d de %d", model.currentPageProperty().get(), model.pages().size()),
                model.currentPageProperty(),
                model.pages()));
    Button toStamp = new Button(tr("Ir al sello"), Icons.icon(Icons.STAMP, 14, "icon-primary"));
    toStamp.setOnAction(event -> goToStamp());
    toStamp.visibleProperty().bind(model.visibleStampProperty());
    toStamp.managedProperty().bind(toStamp.visibleProperty());
    HBox bar = new HBox(6, page, separator(), out, percent, in, fit, separator(), toStamp);
    bar.getStyleClass().add("floating-bar");
    bar.setAlignment(Pos.CENTER);
    bar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    StackPane.setMargin(bar, new Insets(0, 0, 18, 0));
    return bar;
  }

  private Node sidePanel() {
    VBox steps = new VBox(14, documentStep(), certificateStep(), stampStep(), detailsStep());
    steps.setPadding(new Insets(18));
    ScrollPane scroll = new ScrollPane(steps);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("side-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);

    Button sign = new Button(tr("Firmar documento"), Icons.icon(Icons.PEN, 18, "icon-on-accent"));
    sign.getStyleClass().addAll("primary", "sign-button");
    sign.setMaxWidth(Double.MAX_VALUE);
    // Solo la pantalla visible tiene botón predeterminado: las seis comparten la ventana y Enter
    // dispararía el de otra.
    sign.defaultButtonProperty().bind(visibleProperty());
    sign.disableProperty().bind(model.canSignBinding().not());
    sign.setOnAction(event ->
        SaveDialogs.choosePdf(
                getScene().getWindow(),
                tr("Guardar el documento firmado"),
                model.suggestedSignedPath())
            .ifPresent(model::sign));
    Label hint = new Label(tr("Sello de tiempo · PAdES-BASELINE-LTA"));
    hint.getStyleClass().add("muted-small");
    hint.setGraphic(Icons.icon(Icons.SHIELD, 14, "icon-muted"));
    Label error = new StatusLabel(model.statusProperty());
    error
        .visibleProperty()
        .bind(model.statusProperty().map(status -> status.kind() == Status.Kind.ERROR));
    error.managedProperty().bind(error.visibleProperty());
    VBox footer = new VBox(10, error, sign, hint);
    footer.setAlignment(Pos.CENTER);
    footer.getStyleClass().add("side-footer");

    VBox panel = new VBox(scroll, footer);
    panel.getStyleClass().add("side-panel");
    panel.setPrefWidth(360);
    panel.setMinWidth(340);
    return panel;
  }

  private Node documentStep() {
    Label name = new Label();
    name.getStyleClass().add("strong");
    name.textProperty().bind(model.documentProperty().map(document -> document.name()).orElse(""));
    Label pages = new Label();
    pages.getStyleClass().add("muted");
    pages
        .textProperty()
        .bind(
            Bindings.createStringBinding(
                () ->
                    model.pages().size() == 1
                        ? tr("1 página")
                        : tr("%d páginas", model.pages().size()),
                model.pages()));
    // Un nombre largo se acorta con «…» y se ve completo al pasar el puntero; «Cambiar» no.
    Tooltip fullName = new Tooltip();
    fullName.textProperty().bind(name.textProperty());
    name.setTooltip(fullName);
    VBox text = new VBox(2, name, pages);
    text.setMinWidth(0);
    HBox.setHgrow(text, Priority.ALWAYS);
    Button change = new Button(tr("Cambiar"));
    change.getStyleClass().add("link-button");
    change.setMinWidth(Region.USE_PREF_SIZE);
    change.setOnAction(event -> DropZone.choosePdf(getScene().getWindow(), model::openDocument));
    HBox row = new HBox(10, Icons.icon(Icons.DOCUMENT, 22, "icon-primary"), text, change);
    row.setAlignment(Pos.CENTER_LEFT);
    return new StepCard(
        1, tr("Documento"), model.documentProperty().isNotNull(), row, activeContentWarning());
  }

  /** Aviso de contenido activo (JavaScript, adjuntos…) antes de firmar. */
  private Node activeContentWarning() {
    Label warning = new Label();
    warning.getStyleClass().add("change-warning");
    warning.setGraphic(Icons.icon(Icons.WARNING, 14, "icon-warn"));
    warning.setWrapText(true);
    warning
        .textProperty()
        .bind(
            model
                .activeContentProperty()
                .map(found ->
                    tr(
                        "Este PDF tiene contenido activo: %s. Firmador no lo ejecuta, pero otros"
                            + " lectores podrían mostrar algo distinto de lo que ve aquí. Firme"
                            + " solo si confía en el origen.",
                        String.join(
                            ", ",
                            found.stream()
                                .map(content -> content.title().toLowerCase(Locale.ROOT))
                                .toList()))));
    warning.visibleProperty().bind(model.activeContentProperty().map(found -> !found.isEmpty()));
    warning.managedProperty().bind(warning.visibleProperty());
    return warning;
  }

  private Node certificateStep() {
    BooleanBinding ready = model.selectedKeyProperty().isNotNull();

    Label name = new Label();
    name.getStyleClass().add("strong");
    name.textProperty()
        .bind(
            model
                .selectedKeyProperty()
                .map(key -> StampValues.displayName(key.subjectName()))
                .orElse(""));
    Label expiry = new Label();
    expiry.getStyleClass().add("muted");
    expiry
        .textProperty()
        .bind(
            model
                .selectedKeyProperty()
                .map((SigningKey key) ->
                    tr(
                        "Vigente hasta el %s",
                        DateTimeFormatter.ofPattern(tr("dd/MM/yyyy"), Locale.ROOT)
                            .withZone(ZoneId.systemDefault())
                            .format(key.notAfter())))
                .orElse(""));
    Button reread = new Button();
    reread.setGraphic(Icons.icon(Icons.REFRESH, 16, "icon-primary"));
    reread.getStyleClass().add("icon-button");
    reread.setTooltip(new Tooltip(tr("Volver a leer la tarjeta")));
    reread.setAccessibleText(tr("Volver a leer la tarjeta"));
    reread.setOnAction(event -> model.readCard());
    HBox selected =
        new HBox(
            10,
            Icons.icon(Icons.CARD, 22, "icon-success"),
            new VBox(2, name, expiry),
            spacer(),
            reread);
    selected.setAlignment(Pos.CENTER_LEFT);
    selected.visibleProperty().bind(ready);
    selected.managedProperty().bind(ready);

    Button read = new Button(tr("Leer tarjeta"), Icons.icon(Icons.CARD, 18, "icon-on-accent"));
    read.getStyleClass().add("primary");
    read.setMaxWidth(Double.MAX_VALUE);
    read.setOnAction(event -> model.readCard());
    Label help = new Label(tr("Conecte el lector e inserte su tarjeta de firma digital."));
    help.getStyleClass().add("muted");
    help.setWrapText(true);
    VBox missing = new VBox(8, help, read);
    missing.visibleProperty().bind(ready.not());
    missing.managedProperty().bind(ready.not());

    return new StepCard(2, tr("Certificado"), ready, selected, missing);
  }

  private Node stampStep() {
    CheckBox visible = new CheckBox(tr("Mostrar un sello visible"));
    visible.selectedProperty().bindBidirectional(model.visibleStampProperty());

    Node templateRow =
        new TemplateMenu(
            model.templateProperty(),
            templates.catalog().defaultTemplate(),
            templates.saved(),
            this::chooseTemplate,
            templates.edit());

    Label positionTitle = new Label(tr("Posición rápida"));
    positionTitle.getStyleClass().add("muted");
    GridPane positions = new GridPane(8, 8);
    positions.add(positionButton(tr("Abajo a la derecha"), 1, 1, StampCorner.BOTTOM_RIGHT), 0, 0);
    positions.add(positionButton(tr("Abajo a la izquierda"), 0, 1, StampCorner.BOTTOM_LEFT), 1, 0);
    positions.add(positionButton(tr("Arriba a la derecha"), 1, 0, StampCorner.TOP_RIGHT), 2, 0);
    positions.add(positionButton(tr("Centrado"), 0.5, 0.5, StampCorner.CENTER), 3, 0);

    Label tip =
        new Label(
            tr(
                "Arrastre el sello sobre el documento (también a otra hoja), cámbielo de tamaño desde"
                    + " la esquina o haga doble clic donde quiera ubicarlo. Al arrastrarlo se alinea"
                    + " con los márgenes y el centro; con Alt queda libre. Para moverse, arrastre la"
                    + " hoja; para acercar, pellizque en el panel táctil o use Ctrl + rueda."));
    tip.getStyleClass().add("tip");
    tip.setWrapText(true);

    TextField position = field(tr("Cargo (aparece en el sello)"), model.positionProperty());
    VBox options = new VBox(10, templateRow, positionTitle, positions, tip, position);
    options.disableProperty().bind(model.visibleStampProperty().not());
    return new StepCard(3, tr("Sello"), model.documentProperty().isNotNull(), visible, options);
  }

  private Node detailsStep() {
    TextField reason = field(tr("Motivo (opcional)"), model.reasonProperty());
    TextField location = field(tr("Lugar (opcional)"), model.locationProperty());
    return new StepCard(
        4,
        tr("Detalles de la firma"),
        model.reasonProperty().isNotEmpty().or(model.locationProperty().isNotEmpty()),
        reason,
        location);
  }

  private Button positionButton(String text, double x, double y, StampCorner corner) {
    Button button = new Button(null, Icons.pagePosition(x, y));
    button.getStyleClass().add("position-button");
    button.setTooltip(new Tooltip(text));
    button.setAccessibleText(text);
    button.setOnAction(event -> {
      model.placeStamp(corner);
      goToStamp();
    });
    return button;
  }

  private void chooseTemplate() {
    TemplateChooser.choose(
        getScene().getWindow(),
        templates.catalog(),
        executor,
        model.templateProperty()::set,
        model.statusProperty());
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

  private static Node separator() {
    Region line = new Region();
    line.getStyleClass().add("bar-separator");
    return line;
  }
}
