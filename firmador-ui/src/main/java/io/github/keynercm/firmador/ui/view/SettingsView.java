package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.viewmodel.SettingsViewModel;
import java.util.LinkedHashMap;
import java.util.Map;
import javafx.beans.binding.StringExpression;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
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
import javafx.stage.FileChooser;

/**
 * Sección «Ajustes»: dónde y con qué nombre se guardan los firmados, la TSA, el proxy y el tema.
 */
final class SettingsView extends BorderPane {

  /** Ancho máximo del contenido, para que las líneas no se estiren en pantallas anchas. */
  private static final double CONTENT_WIDTH = 720;

  private final SettingsViewModel model;

  SettingsView(SettingsViewModel model) {
    this.model = model;
    getStyleClass().add("settings-view");

    Label title = new Label(tr("Ajustes"));
    title.getStyleClass().add("section-title");
    Label subtitle =
        new Label(
            tr("Se guardan en su equipo y se aplican desde la próxima firma, sin reiniciar."));
    subtitle.getStyleClass().add("muted");
    subtitle.setWrapText(true);

    VBox content =
        new VBox(
            16,
            new VBox(4, title, subtitle),
            outputCard(),
            timestampCard(),
            networkCard(),
            cardCard(),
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
    ToggleButton beside = choice(tr("Junto al original"), where);
    ToggleButton fixed = choice(tr("En una carpeta fija"), where);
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
                .orElse(tr("Ninguna carpeta elegida")));
    Button chooseFolder =
        new Button(tr("Elegir carpeta…"), Icons.icon(Icons.FOLDER, 16, "icon-primary"));
    chooseFolder.setMinWidth(Region.USE_PREF_SIZE);
    chooseFolder.setOnAction(event ->
        SaveDialogs.chooseFolder(
                getScene().getWindow(),
                tr("Carpeta para los documentos firmados"),
                model.outputFolderProperty().get())
            .ifPresent(model.outputFolderProperty()::set));
    Label folderNote =
        new Label(
            tr(
                "Si la carpeta deja de existir (por ejemplo, una memoria USB desconectada), el"
                    + " firmado se guarda junto al original."));
    folderNote.getStyleClass().add("muted-small");
    folderNote.setWrapText(true);
    HBox folderRow = new HBox(10, chooseFolder, folder);
    folderRow.setAlignment(Pos.CENTER_LEFT);
    VBox folderBox = new VBox(6, folderRow, problem(model.folderProblemBinding()), folderNote);
    folderBox.visibleProperty().bind(model.besideOriginalProperty().not());
    folderBox.managedProperty().bind(folderBox.visibleProperty());

    Label suffixLabel = new Label(tr("Sufijo del nombre"));
    suffixLabel.getStyleClass().add("strong");
    TextField suffix = new TextField();
    suffix.setPromptText(Settings.DEFAULT_SUFFIX);
    suffix.setAccessibleText(tr("Sufijo del nombre del documento firmado"));
    suffix.setPrefColumnCount(16);
    suffix.setMaxWidth(260);
    suffix.textProperty().bindBidirectional(model.suffixProperty());
    Label example = new Label();
    example.getStyleClass().add("muted");
    example.textProperty().bind(model.exampleBinding());
    Label suffixNote =
        new Label(
            tr("Nunca se reemplaza un archivo: si el nombre existe, se agrega « (2)», « (3)»…"));
    suffixNote.getStyleClass().add("muted-small");
    suffixNote.setWrapText(true);

    return card(
        Icons.FOLDER,
        tr("Documentos firmados"),
        label(tr("Dónde guardarlos")),
        whereChoice,
        folderBox,
        new VBox(6, suffixLabel, suffix, problem(model.suffixProblemBinding()), example),
        suffixNote);
  }

  private Node timestampCard() {
    ToggleGroup which = new ToggleGroup();
    ToggleButton sinpe = choice(tr("TSA SINPE (recomendada)"), which);
    ToggleButton other = choice(tr("Otra TSA"), which);
    bindChoice(sinpe, other, model.sinpeTimestampsProperty());
    HBox whichChoice = new HBox(sinpe, other);
    whichChoice.getStyleClass().add("choice-group");
    whichChoice.setMaxWidth(Region.USE_PREF_SIZE);

    Label sinpeAddress = new Label(Settings.SINPE_TSA.toString());
    sinpeAddress.getStyleClass().add("muted");
    sinpeAddress.visibleProperty().bind(model.sinpeTimestampsProperty());
    sinpeAddress.managedProperty().bind(sinpeAddress.visibleProperty());

    TextField address = new TextField();
    address.setPromptText(tr("https://…"));
    address.setAccessibleText(tr("Dirección de la otra TSA"));
    address.textProperty().bindBidirectional(model.customTimestampAuthorityProperty());
    VBox otherBox = new VBox(6, address, problem(model.timestampProblemBinding()));
    otherBox.visibleProperty().bind(model.sinpeTimestampsProperty().not());
    otherBox.managedProperty().bind(otherBox.visibleProperty());

    Label tip =
        new Label(
            tr(
                "Cualquier TSA tiene que estar reconocida por la raíz nacional de Costa Rica. Si no"
                    + " lo está, la firma no alcanza el nivel de largo plazo, se rechaza y el documento"
                    + " no se guarda."));
    tip.getStyleClass().add("tip");
    tip.setWrapText(true);
    tip.setMaxWidth(Double.MAX_VALUE);

    return card(
        Icons.CLOCK,
        tr("Sello de tiempo"),
        label(tr("Autoridad de sellado de tiempo (TSA)")),
        whichChoice,
        sinpeAddress,
        otherBox,
        tip);
  }

  /** Red: un proxy HTTP opcional, para redes que no dejan salir a internet sin él. */
  private Node networkCard() {
    CheckBox use = new CheckBox(tr("Conectarse por un servidor proxy"));
    use.selectedProperty().bindBidirectional(model.useProxyProperty());

    Label hostLabel = new Label(tr("Servidor"));
    hostLabel.getStyleClass().add("strong");
    TextField host = new TextField();
    host.setPromptText("proxy.empresa.cr");
    host.setAccessibleText(tr("Servidor proxy"));
    host.setPrefColumnCount(22);
    host.textProperty().bindBidirectional(model.proxyHostProperty());
    hostLabel.setLabelFor(host);
    Label portLabel = new Label(tr("Puerto"));
    portLabel.getStyleClass().add("strong");
    TextField port = new TextField();
    port.setPromptText("8080");
    port.setAccessibleText(tr("Puerto del proxy"));
    port.setPrefColumnCount(6);
    port.setMaxWidth(110);
    port.textProperty().bindBidirectional(model.proxyPortProperty());
    portLabel.setLabelFor(port);
    HBox fields = new HBox(12, new VBox(6, hostLabel, host), new VBox(6, portLabel, port));
    VBox proxyBox = new VBox(6, fields, problem(model.proxyProblemBinding()));
    proxyBox.visibleProperty().bind(model.useProxyProperty());
    proxyBox.managedProperty().bind(proxyBox.visibleProperty());

    Label note =
        new Label(
            tr(
                "Actívelo solo si su red no deja salir a internet sin proxy. Por él pasan los"
                    + " sellos de tiempo y las consultas de revocación. Las direcciones que vienen"
                    + " de los documentos se siguen revisando en este equipo: si no son públicas,"
                    + " no se consultan. No se admiten proxies con usuario y contraseña."));
    note.getStyleClass().add("muted-small");
    note.setWrapText(true);
    return card(Icons.GLOBE, tr("Red"), use, proxyBox, note);
  }

  /** Tarjeta: la librería PKCS#11 del controlador, necesaria fuera de Windows. */
  private Node cardCard() {
    Label library = new Label();
    library.getStyleClass().add("strong");
    library.setWrapText(true);
    library
        .textProperty()
        .bind(
            model
                .pkcs11LibraryProperty()
                .map(path -> String.valueOf(path.toAbsolutePath()))
                .orElse(tr("Almacén de certificados de Windows")));
    Button choose = new Button(tr("Elegir librería…"), Icons.icon(Icons.CARD, 16, "icon-primary"));
    choose.setMinWidth(Region.USE_PREF_SIZE);
    choose.setOnAction(event -> chooseLibrary());
    Button clear = new Button(tr("Usar el almacén de Windows"));
    clear.getStyleClass().add("link-button");
    clear.setOnAction(event -> model.pkcs11LibraryProperty().set(null));
    clear.visibleProperty().bind(model.pkcs11LibraryProperty().isNotNull());
    clear.managedProperty().bind(clear.visibleProperty());
    HBox row = new HBox(10, choose, library, clear);
    row.setAlignment(Pos.CENTER_LEFT);
    Label note =
        new Label(
            tr(
                "En Windows no hace falta: se usa el almacén de certificados y el PIN lo pide el"
                    + " controlador de la tarjeta. En Linux y macOS elija la librería PKCS#11 que"
                    + " instaló el controlador del BCCR; el PIN se escribe en una ventana de"
                    + " Firmador y se borra de la memoria apenas la tarjeta lo usa."));
    note.getStyleClass().add("muted-small");
    note.setWrapText(true);
    return card(Icons.CARD, tr("Tarjeta"), label(tr("Librería PKCS#11")), row, note);
  }

  private void chooseLibrary() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(tr("Librería PKCS#11 del controlador de la tarjeta"));
    chooser
        .getExtensionFilters()
        .add(
            new FileChooser.ExtensionFilter(tr("Librerías"), "*.dll", "*.so", "*.so.*", "*.dylib"));
    java.io.File chosen = chooser.showOpenDialog(getScene().getWindow());
    if (chosen != null) {
      model.pkcs11LibraryProperty().set(chosen.toPath().toAbsolutePath());
    }
  }

  private Node historyCard() {
    CheckBox keep = new CheckBox(tr("Anotar cada firma en el historial"));
    keep.selectedProperty().bindBidirectional(model.keepHistoryProperty());
    Label note =
        new Label(
            tr(
                "Se anotan la fecha, el nombre, la ruta y el SHA-256 del firmado, solo en este equipo."
                    + " Nunca se guarda el documento. Las anotaciones se pueden quitar o borrar desde"
                    + " Historial."));
    note.getStyleClass().add("muted-small");
    note.setWrapText(true);
    return card(Icons.CLOCK, tr("Historial de firmas"), keep, note);
  }

  private Node appearanceCard() {
    Map<Settings.Theme, ToggleButton> themes = new LinkedHashMap<>();
    ToggleGroup themeGroup = new ToggleGroup();
    themes.put(Settings.Theme.SYSTEM, choice(tr("Como el sistema"), themeGroup));
    themes.put(Settings.Theme.LIGHT, choice(tr("Claro"), themeGroup));
    themes.put(Settings.Theme.DARK, choice(tr("Oscuro"), themeGroup));

    // Cada idioma se nombra en su propio idioma, para encontrarlo aunque no se entienda el otro.
    Map<Settings.LanguageChoice, ToggleButton> languages = new LinkedHashMap<>();
    ToggleGroup languageGroup = new ToggleGroup();
    languages.put(Settings.LanguageChoice.SYSTEM, choice(tr("Como el sistema"), languageGroup));
    languages.put(Settings.LanguageChoice.SPANISH, choice("Español", languageGroup));
    languages.put(Settings.LanguageChoice.ENGLISH, choice("English", languageGroup));

    return card(
        Icons.MOON,
        tr("Apariencia"),
        label(tr("Tema")),
        choiceGroup(themes, themeGroup, model.themeProperty()),
        label(tr("Idioma")),
        choiceGroup(languages, languageGroup, model.languageProperty()));
  }

  /** Botones de una sola elección enlazados en ambos sentidos con una propiedad. */
  private static <T> HBox choiceGroup(
      Map<T, ToggleButton> buttons, ToggleGroup group, ObjectProperty<T> value) {
    Runnable select =
        () -> {
          ToggleButton button = buttons.get(value.get());
          if (button != null && !button.isSelected()) {
            button.setSelected(true);
          }
        };
    select.run();
    value.addListener((observable, previous, next) -> select.run());
    group
        .selectedToggleProperty()
        .addListener((observable, previous, next) -> {
          if (next == null) {
            previous.setSelected(true);
            return;
          }
          buttons.forEach((option, button) -> {
            if (button.isSelected()) {
              value.set(option);
            }
          });
        });
    HBox choices = new HBox();
    choices.getChildren().addAll(buttons.values());
    choices.getStyleClass().add("choice-group");
    choices.setMaxWidth(Region.USE_PREF_SIZE);
    return choices;
  }

  private Node footer() {
    StatusLabel status = new StatusLabel(model.statusProperty());
    HBox.setHgrow(status, Priority.ALWAYS);

    Button defaults = new Button(tr("Valores de fábrica"));
    defaults.getStyleClass().add("link-button");
    defaults.setOnAction(event -> model.restoreDefaults());
    Button discard = new Button(tr("Descartar"));
    discard.disableProperty().bind(model.dirtyBinding().not());
    discard.setOnAction(event -> model.discard());
    Button save = new Button(tr("Guardar cambios"), Icons.icon(Icons.CHECK, 16, "icon-on-accent"));
    save.getStyleClass().add("primary");
    // Solo la pantalla visible tiene botón predeterminado: las seis comparten la ventana y Enter
    // dispararía el de otra.
    save.defaultButtonProperty().bind(visibleProperty());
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
