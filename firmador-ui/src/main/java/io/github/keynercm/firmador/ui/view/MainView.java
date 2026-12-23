package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.BatchViewModel;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel;
import io.github.keynercm.firmador.ui.viewmodel.SettingsViewModel;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import io.github.keynercm.firmador.ui.viewmodel.TemplateEditorViewModel;
import io.github.keynercm.firmador.ui.viewmodel.ValidationViewModel;
import java.nio.file.Path;
import java.util.function.Consumer;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.WeakInvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Ventana principal: barra lateral con la identidad, las secciones y el estado de la tarjeta. */
public final class MainView extends BorderPane {

  /** Firma, lote o plantilla en curso: cerrar la ventana ahora los interrumpiría. */
  private final BooleanBinding working;

  /** Clase de estilo de la raíz que activa los colores del tema oscuro. */
  static final String DARK_THEME = "tema-oscuro";

  /** Ancho de ventana por debajo del cual la barra lateral muestra solo los íconos. */
  static final double COMPACT_SIDEBAR_BELOW = 1000;

  private final InvalidationListener themeListener;
  private final ToggleButton settingsTab;

  /**
   * Crea la ventana principal.
   *
   * @param sign ViewModel de firma
   * @param batch ViewModel de firma por lotes
   * @param validation ViewModel de validación
   * @param templateEditor ViewModel del editor de plantillas
   * @param settings ViewModel de los ajustes
   * @param history ViewModel del historial de firmas
   * @param preview vista previa de páginas
   * @param templates plantillas de sello
   * @param executor ejecutor de trabajo en segundo plano
   * @param openUri abre un archivo o carpeta con la aplicación del sistema
   */
  public MainView(
      SignViewModel sign,
      BatchViewModel batch,
      ValidationViewModel validation,
      TemplateEditorViewModel templateEditor,
      SettingsViewModel settings,
      HistoryViewModel history,
      PdfPreview preview,
      TemplateCatalog templates,
      UiExecutor executor,
      Consumer<String> openUri) {
    getStyleClass().add("main");
    ToggleButton[] templatesTabHolder = new ToggleButton[1];
    TemplateOptions templateOptions =
        new TemplateOptions(
            templates, templateEditor.saved(), () -> templatesTabHolder[0].setSelected(true));
    ToggleButton[] historyTabHolder = new ToggleButton[1];
    RecentDocuments recent =
        new RecentDocuments(history, openUri, () -> historyTabHolder[0].setSelected(true));
    ToggleButton[] validateTabHolder = new ToggleButton[1];
    Consumer<Path> validateDocument =
        path -> {
          validateTabHolder[0].setSelected(true);
          validation.validate(path);
        };
    SignView signView =
        new SignView(sign, preview, templateOptions, recent, executor, openUri, validateDocument);
    BatchView batchView =
        new BatchView(batch, templateOptions, settings.savedProperty(), executor, openUri);
    ValidateView validateView = new ValidateView(validation, openUri);
    ToggleButton[] signTabHolder = new ToggleButton[1];
    TemplateEditorView templateView =
        new TemplateEditorView(
            templateEditor,
            template -> {
              sign.templateProperty().set(template);
              signTabHolder[0].setSelected(true);
            });
    SettingsView settingsView = new SettingsView(settings);
    HistoryView historyView = new HistoryView(history, validateDocument, openUri);
    StackPane content =
        new StackPane(signView, batchView, validateView, templateView, historyView, settingsView);

    ToggleGroup sections = new ToggleGroup();
    ToggleButton signTab = section(tr("Firmar"), Icons.PEN, sections);
    ToggleButton batchTab = section(tr("Lote"), Icons.LAYERS, sections);
    ToggleButton validateTab = section(tr("Validar"), Icons.SHIELD, sections);
    ToggleButton templatesTab = section(tr("Plantillas"), Icons.STAMP, sections);
    ToggleButton historyTab = section(tr("Historial"), Icons.CLOCK, sections);
    settingsTab = section(tr("Ajustes"), Icons.SLIDERS, sections);
    validateTabHolder[0] = validateTab;
    templatesTabHolder[0] = templatesTab;
    historyTabHolder[0] = historyTab;
    // Los recientes de Firmar salen del historial: se leen al abrir y después de cada firma.
    history.refresh();
    sign.lastSignedProperty().addListener((observable, previous, next) -> history.refresh());
    batch
        .busyProperty()
        .addListener((observable, wasBusy, busy) -> {
          if (!busy) {
            history.refresh();
          }
        });
    signTabHolder[0] = signTab;
    signTab.setSelected(true);
    sections
        .selectedToggleProperty()
        .addListener((observable, previous, next) -> {
          if (next == null) {
            previous.setSelected(true);
          }
        });
    signView.visibleProperty().bind(signTab.selectedProperty());
    batchView.visibleProperty().bind(batchTab.selectedProperty());
    validateView.visibleProperty().bind(validateTab.selectedProperty());
    templateView.visibleProperty().bind(templatesTab.selectedProperty());
    historyView.visibleProperty().bind(historyTab.selectedProperty());
    settingsView.visibleProperty().bind(settingsTab.selectedProperty());
    // Cada vez que se abre, el historial se relee y se revisan los archivos.
    historyTab
        .selectedProperty()
        .addListener((observable, previous, selected) -> {
          if (selected) {
            history.refresh();
          }
        });
    VBox nav = new VBox(4, signTab, batchTab, validateTab, templatesTab, historyTab, settingsTab);
    // Mientras se firma, se firma un lote, se valida, se guarda una plantilla o se revisa el
    // historial, no se cambia de sección: así no se pueden cambiar la TSA, la librería de la
    // tarjeta o el idioma a mitad del trabajo.
    nav.disableProperty()
        .bind(
            sign.busyProperty()
                .or(batch.busyProperty())
                .or(validation.busyProperty())
                .or(templateEditor.busyProperty())
                .or(history.busyProperty()));
    working = sign.busyProperty().or(batch.busyProperty()).or(templateEditor.busyProperty());

    // Con un documento abierto en Firmar el visor manda: la barra queda en íconos para dejarle el
    // ancho. También en ventanas angostas.
    BooleanBinding compact =
        widthProperty()
            .lessThan(COMPACT_SIDEBAR_BELOW)
            .or(signTab.selectedProperty().and(sign.documentProperty().isNotNull()));
    setLeft(sidebar(sign, nav, compact));
    setCenter(content);

    ObservableValue<Settings> saved = settings.savedProperty();
    ObservableValue<ColorScheme> system = Platform.getPreferences().colorSchemeProperty();
    themeListener = observable -> applyTheme(saved.getValue().theme(), system.getValue());
    saved.addListener(themeListener);
    // La preferencia del sistema vive más que la ventana: se escucha sin retenerla.
    system.addListener(new WeakInvalidationListener(themeListener));
    sceneProperty().addListener(themeListener);
    themeListener.invalidated(saved);
  }

  /** {@return si hay una firma, un lote o una plantilla en curso} */
  public boolean isWorking() {
    return working.get();
  }

  /** Muestra la sección de ajustes, por ejemplo al volver a armar la ventana en otro idioma. */
  public void showSettings() {
    settingsTab.setSelected(true);
  }

  /**
   * Aplica el tema: los colores con la clase de estilo y la barra de título de la ventana con la
   * preferencia de color de la escena.
   */
  private void applyTheme(Settings.Theme theme, ColorScheme system) {
    boolean dark =
        theme == Settings.Theme.DARK
            || (theme == Settings.Theme.SYSTEM && system == ColorScheme.DARK);
    getStyleClass().remove(DARK_THEME);
    if (dark) {
      getStyleClass().add(DARK_THEME);
    }
    if (getScene() != null) {
      getScene().getPreferences().setColorScheme(dark ? ColorScheme.DARK : ColorScheme.LIGHT);
    }
  }

  /**
   * Barra lateral: identidad arriba, secciones y, al pie, la tarjeta leída. En ventanas angostas (o
   * con fuentes más anchas, como en Linux) muestra solo los íconos; cada sección conserva su texto
   * para los lectores de pantalla y lo muestra al pasar el puntero.
   */
  private static Node sidebar(SignViewModel sign, VBox nav, ObservableBooleanValue compact) {
    StackPane logo = new StackPane(Icons.icon(Icons.PEN, 20, "icon"));
    logo.getStyleClass().add("logo");
    logo.setMinSize(38, 38);
    logo.setMaxSize(38, 38);
    Label title = new Label(tr("Firmador Digital"));
    title.getStyleClass().add("app-title");
    Label subtitle = new Label(tr("Firma digital de Costa Rica"));
    subtitle.getStyleClass().add("app-subtitle");
    subtitle.setWrapText(true);
    VBox brandText = new VBox(0, title, subtitle);
    showUnless(brandText, compact);
    HBox brand = new HBox(12, logo, brandText);
    brand.setAlignment(Pos.CENTER_LEFT);
    brand.setPadding(new Insets(0, 4, 20, 4));

    for (Node item : nav.getChildren()) {
      ToggleButton section = (ToggleButton) item;
      section.setMaxWidth(Double.MAX_VALUE);
      compactable(section, compact);
    }

    Label card = new Label();
    card.getStyleClass().add("card-status");
    card.setGraphic(Icons.icon(Icons.CARD, 18, "icon-on-dark"));
    card.setWrapText(true);
    card.setMaxWidth(Double.MAX_VALUE);
    card.textProperty().bind(cardText(sign));
    compactable(card, compact);

    Region separator = new Region();
    separator.getStyleClass().add("sidebar-separator");
    Region push = new Region();
    VBox.setVgrow(push, Priority.ALWAYS);
    VBox sidebar = new VBox(0, brand, nav, push, separator, card);
    sidebar.getStyleClass().add("sidebar");
    sidebar.setFillWidth(true);
    sidebar.prefWidthProperty().bind(Bindings.when(compact).then(64).otherwise(232));
    sidebar.minWidthProperty().bind(sidebar.prefWidthProperty());
    sidebar.maxWidthProperty().bind(sidebar.prefWidthProperty());
    compact.addListener((observable, was, now) -> setCompact(sidebar, now));
    setCompact(sidebar, compact.get());
    return sidebar;
  }

  /** Texto de la tarjeta: el nombre del titular o «Tarjeta sin leer». */
  static ObservableValue<String> cardText(SignViewModel sign) {
    return sign.selectedKeyProperty()
        .map(key -> StampValues.displayName(key.subjectName()))
        .orElse(tr("Tarjeta sin leer"));
  }

  private static void setCompact(Node sidebar, boolean compact) {
    sidebar.getStyleClass().remove("compact");
    if (compact) {
      sidebar.getStyleClass().add("compact");
    }
  }

  private static void showUnless(Node node, ObservableBooleanValue hidden) {
    node.visibleProperty().bind(Bindings.not(hidden));
    node.managedProperty().bind(node.visibleProperty());
  }

  /** En la barra compacta queda el ícono; el texto sigue para el lector y como ayuda emergente. */
  private static void compactable(Labeled labeled, ObservableBooleanValue compact) {
    labeled
        .contentDisplayProperty()
        .bind(
            Bindings.when(compact)
                .then(ContentDisplay.GRAPHIC_ONLY)
                .otherwise(ContentDisplay.LEFT));
    Tooltip tooltip = new Tooltip();
    tooltip.textProperty().bind(labeled.textProperty());
    compact.addListener((observable, was, now) -> labeled.setTooltip(now ? tooltip : null));
    labeled.setTooltip(compact.get() ? tooltip : null);
    labeled.accessibleTextProperty().bind(labeled.textProperty());
  }

  private static ToggleButton section(String text, String icon, ToggleGroup group) {
    ToggleButton button = new ToggleButton(text, Icons.icon(icon, 18, "icon-on-dark"));
    button.setToggleGroup(group);
    button.getStyleClass().add("nav-item");
    return button;
  }
}
