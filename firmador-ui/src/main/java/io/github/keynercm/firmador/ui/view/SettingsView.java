package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.viewmodel.SettingsViewModel;
import java.util.LinkedHashMap;
import java.util.Map;
import javafx.beans.binding.StringExpression;
import javafx.beans.property.BooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Sección «Ajustes»: dónde y con qué nombre se guardan los firmados, la TSA y el tema. */
final class SettingsView extends BorderPane {

  /** Ancho máximo del contenido, para que las líneas no se estiren en pantallas anchas. */
  private static final double CONTENT_WIDTH = 720;

  private final SettingsViewModel model;

  SettingsView(SettingsViewModel model) {
    this.model = model;
    getStyleClass().add("settings-view");

    Label title = new Label("Ajustes");
    title.getStyleClass().add("section-title");
    Label subtitle =
        new Label("Se guardan en su equipo y se aplican desde la próxima firma, sin reiniciar.");
    subtitle.getStyleClass().add("muted");
    subtitle.setWrapText(true);

    VBox content =
        new VBox(
            16,
            new VBox(4, title, subtitle),
            outputCard(),
            timestampCard(),
            historyCard(),
            appearanceCard());
    content.setPadding(new Insets(24));
    content.setMaxWidth(CONTENT_WIDTH);
    BorderPane centered = new BorderPane(content);
    BorderPane.setAlignment(content, Pos.TOP_CENTER);
    ScrollPane scroll = new ScrollPane(centered);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("plain-scroll");

    setCenter(scroll);
    setBottom(footer());
  }

  private Node outputCard() {
    ToggleGroup where = new ToggleGroup();
    ToggleButton beside = choice("Junto al original", where);
    ToggleButton fixed = choice("En una carpeta fija", where);
    bindChoice(beside, fixed, model.besideOriginalProperty());
    HBox whereChoice = new HBox(beside, fixed);
    whereChoice.getStyleClass().add("choice-group");
    whereChoice.setMaxWidth(Region.USE_PREF_SIZE);

    Label folder = new Label();
    folder.getStyleClass().add("strong");
    folder.setWrapText(true);
    folder
        .textProperty()
        .bind(
            model
                .outputFolderProperty()
                .map(path -> String.valueOf(path.toAbsolutePath()))
                .orElse("Ninguna carpeta elegida"));
    Button chooseFolder =
        new Button("Elegir carpeta…", Icons.icon(Icons.FOLDER, 16, "icon-primary"));
    chooseFolder.setMinWidth(Region.USE_PREF_SIZE);
    chooseFolder.setOnAction(event ->
        SaveDialogs.chooseFolder(
                getScene().getWindow(),
                "Carpeta para los documentos firmados",
                model.outputFolderProperty().get())
            .ifPresent(model.outputFolderProperty()::set));
    Label folderNote =
        new Label(
            "Si la carpeta deja de existir (por ejemplo, una memoria USB desconectada), el"
                + " firmado se guarda junto al original.");
    folderNote.getStyleClass().add("muted-small");
    folderNote.setWrapText(true);
    HBox folderRow = new HBox(10, chooseFolder, folder);
    folderRow.setAlignment(Pos.CENTER_LEFT);
    VBox folderBox = new VBox(6, folderRow, problem(model.folderProblemBinding()), folderNote);
    folderBox.visibleProperty().bind(model.besideOriginalProperty().not());
    folderBox.managedProperty().bind(folderBox.visibleProperty());

    Label suffixLabel = new Label("Sufijo del nombre");
    suffixLabel.getStyleClass().add("strong");
    TextField suffix = new TextField();
    suffix.setPromptText(Settings.DEFAULT_SUFFIX);
    suffix.setAccessibleText("Sufijo del nombre del documento firmado");
    suffix.setPrefColumnCount(16);
    suffix.setMaxWidth(260);
    suffix.textProperty().bindBidirectional(model.suffixProperty());
    Label example = new Label();
    example.getStyleClass().add("muted");
    example.textProperty().bind(model.exampleBinding());
    Label suffixNote =
        new Label("Nunca se reemplaza un archivo: si el nombre existe, se agrega « (2)», « (3)»…");
    suffixNote.getStyleClass().add("muted-small");
    suffixNote.setWrapText(true);

    return card(
        Icons.FOLDER,
        "Documentos firmados",
        label("Dónde guardarlos"),
        whereChoice,
        folderBox,
        new VBox(6, suffixLabel, suffix, problem(model.suffixProblemBinding()), example),
        suffixNote);
  }

  private Node timestampCard() {
    ToggleGroup which = new ToggleGroup();
    ToggleButton sinpe = choice("TSA SINPE (recomendada)", which);
    ToggleButton other = choice("Otra TSA", which);
    bindChoice(sinpe, other, model.sinpeTimestampsProperty());
    HBox whichChoice = new HBox(sinpe, other);
    whichChoice.getStyleClass().add("choice-group");
    whichChoice.setMaxWidth(Region.USE_PREF_SIZE);

    Label sinpeAddress = new Label(Settings.SINPE_TSA.toString());
    sinpeAddress.getStyleClass().add("muted");
    sinpeAddress.visibleProperty().bind(model.sinpeTimestampsProperty());
    sinpeAddress.managedProperty().bind(sinpeAddress.visibleProperty());

    TextField address = new TextField();
    address.setPromptText("https://…");
    address.setAccessibleText("Dirección de la otra TSA");
    address.textProperty().bindBidirectional(model.customTimestampAuthorityProperty());
    VBox otherBox = new VBox(6, address, problem(model.timestampProblemBinding()));
    otherBox.visibleProperty().bind(model.sinpeTimestampsProperty().not());
    otherBox.managedProperty().bind(otherBox.visibleProperty());

    Label tip =
        new Label(
            "Cualquier TSA tiene que estar reconocida por la raíz nacional de Costa Rica. Si no"
                + " lo está, la firma no alcanza el nivel de largo plazo, se rechaza y el documento"
                + " no se guarda.");
    tip.getStyleClass().add("tip");
    tip.setWrapText(true);
    tip.setMaxWidth(Double.MAX_VALUE);

    return card(
        Icons.CLOCK,
        "Sello de tiempo",
        label("Autoridad de sellado de tiempo (TSA)"),
        whichChoice,
        sinpeAddress,
        otherBox,
        tip);
  }

  private Node historyCard() {
    CheckBox keep = new CheckBox("Anotar cada firma en el historial");
    keep.selectedProperty().bindBidirectional(model.keepHistoryProperty());
    Label note =
        new Label(
            "Se anotan la fecha, el nombre, la ruta y el SHA-256 del firmado, solo en este equipo."
                + " Nunca se guarda el documento. Las anotaciones se pueden quitar o borrar desde"
                + " Historial.");
    note.getStyleClass().add("muted-small");
    note.setWrapText(true);
    return card(Icons.CLOCK, "Historial de firmas", keep, note);
  }

  private Node appearanceCard() {
    ToggleGroup themes = new ToggleGroup();
    Map<Settings.Theme, ToggleButton> buttons = new LinkedHashMap<>();
    buttons.put(Settings.Theme.SYSTEM, choice("Como el sistema", themes));
    buttons.put(Settings.Theme.LIGHT, choice("Claro", themes));
    buttons.put(Settings.Theme.DARK, choice("Oscuro", themes));
    Runnable select =
        () -> {
          ToggleButton button = buttons.get(model.themeProperty().get());
          if (button != null && !button.isSelected()) {
            button.setSelected(true);
          }
        };
    select.run();
    model.themeProperty().addListener((observable, previous, next) -> select.run());
    themes
        .selectedToggleProperty()
        .addListener((observable, previous, next) -> {
          if (next == null) {
            previous.setSelected(true);
            return;
          }
          buttons.forEach((theme, button) -> {
            if (button.isSelected()) {
              model.themeProperty().set(theme);
            }
          });
        });
    HBox themeChoice = new HBox();
    themeChoice.getChildren().addAll(buttons.values());
    themeChoice.getStyleClass().add("choice-group");
    themeChoice.setMaxWidth(Region.USE_PREF_SIZE);

    return card(Icons.MOON, "Apariencia", label("Tema"), themeChoice);
  }

  private Node footer() {
    StatusLabel status = new StatusLabel(model.statusProperty());
    HBox.setHgrow(status, Priority.ALWAYS);

    Button defaults = new Button("Valores de fábrica");
    defaults.getStyleClass().add("link-button");
    defaults.setOnAction(event -> model.restoreDefaults());
    Button discard = new Button("Descartar");
    discard.disableProperty().bind(model.dirtyBinding().not());
    discard.setOnAction(event -> model.discard());
    Button save = new Button("Guardar cambios", Icons.icon(Icons.CHECK, 16, "icon-on-accent"));
    save.getStyleClass().add("primary");
    save.setDefaultButton(true);
    save.disableProperty().bind(model.canSaveBinding().not());
    save.setOnAction(event -> model.save());

    HBox footer = new HBox(10, status, defaults, discard, save);
    footer.setAlignment(Pos.CENTER_RIGHT);
    footer.getStyleClass().add("side-footer");
    return footer;
  }

  private static VBox card(String icon, String title, Node... content) {
    Label titleLabel = new Label(title, Icons.icon(icon, 18, "icon-primary"));
    titleLabel.getStyleClass().add("step-title");
    titleLabel.setGraphicTextGap(10);
    VBox card = new VBox(10, titleLabel);
    card.getChildren().addAll(content);
    card.getStyleClass().add("step-card");
    return card;
  }

  private static Label label(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("strong");
    return label;
  }

  /** Mensaje de error de un campo; ocupa lugar solo cuando hay un problema. */
  private static Label problem(StringExpression message) {
    Label label = new Label();
    label.getStyleClass().add("field-problem");
    label.setWrapText(true);
    label.textProperty().bind(message);
    label.visibleProperty().bind(message.isNotEmpty());
    label.managedProperty().bind(label.visibleProperty());
    return label;
  }

  /** Une dos opciones excluyentes con una propiedad que vale verdadero para la primera. */
  private static void bindChoice(ToggleButton first, ToggleButton second, BooleanProperty value) {
    Runnable select = () -> (value.get() ? first : second).setSelected(true);
    select.run();
    value.addListener((observable, previous, next) -> select.run());
    first
        .getToggleGroup()
        .selectedToggleProperty()
        .addListener((observable, previous, next) -> {
          if (next == null) {
            previous.setSelected(true);
          } else {
            value.set(first.isSelected());
          }
        });
  }

  private static ToggleButton choice(String text, ToggleGroup group) {
    ToggleButton button = new ToggleButton(text);
    button.setToggleGroup(group);
    button.getStyleClass().add("choice");
    return button;
  }
}
