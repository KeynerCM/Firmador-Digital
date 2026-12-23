package io.github.keynercm.firmador.ui.fx;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.i18n.Language;
import io.github.keynercm.firmador.domain.i18n.Translator;
import io.github.keynercm.firmador.ui.UiServices;
import io.github.keynercm.firmador.ui.view.CloseConfirmation;
import io.github.keynercm.firmador.ui.view.MainView;
import io.github.keynercm.firmador.ui.viewmodel.BatchViewModel;
import io.github.keynercm.firmador.ui.viewmodel.HistoryViewModel;
import io.github.keynercm.firmador.ui.viewmodel.SettingsViewModel;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import io.github.keynercm.firmador.ui.viewmodel.TemplateEditorViewModel;
import io.github.keynercm.firmador.ui.viewmodel.ValidationViewModel;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.stage.Screen;
import javafx.stage.Stage;

/**
 * Aplicación JavaFX: crea los ViewModels, la ventana y la hoja de estilos.
 *
 * <p>Vive en un paquete no exportado y abierto solo a JavaFX, que la instancia por reflexión.
 */
public final class FirmadorFxApp extends Application {

  /** Ancho mínimo de la ventana, en puntos. */
  static final double MIN_WIDTH = 760;

  /** Alto mínimo de la ventana, en puntos. */
  static final double MIN_HEIGHT = 500;

  private static final AtomicReference<UiServices> SERVICES = new AtomicReference<>();

  private FxExecutor executor;

  /** Firma de la ventana vigente: al salir se cierra la tarjeta que haya quedado abierta. */
  private SignViewModel currentSign;

  /** Constructor que usa JavaFX al iniciar la aplicación. */
  public FirmadorFxApp() {
    // JavaFX crea la instancia por reflexión.
  }

  @Override
  public void start(Stage stage) {
    UiServices services =
        Objects.requireNonNull(SERVICES.get(), tr("La interfaz no se inició con FirmadorDesktop"));
    executor = new FxExecutor();
    Scene scene = new Scene(new BorderPane(), 1180, 760);
    scene.setRoot(mainView(services, scene, false));
    scene
        .getStylesheets()
        .add(
            Objects.requireNonNull(
                    FirmadorFxApp.class.getResource("/io/github/keynercm/firmador/ui/firmador.css"))
                .toExternalForm());
    stage.setTitle(tr("Firmador Digital"));
    for (int size : new int[] {16, 32, 64, 256}) {
      stage
          .getIcons()
          .add(
              new Image(
                  Objects.requireNonNull(
                          FirmadorFxApp.class.getResource(
                              "/io/github/keynercm/firmador/ui/icono-" + size + ".png"))
                      .toExternalForm()));
    }
    // Mínimo que cabe en un portátil 1366×768 al 150 % o 1920×1080 al 200 % (unos 910×512 o 960×540
    // puntos útiles): la cabecera ya pasa a su forma compacta en ventanas angostas.
    stage.setMinWidth(MIN_WIDTH);
    stage.setMinHeight(MIN_HEIGHT);
    stage.setScene(scene);
    // Con una firma, un lote o una plantilla en curso, cerrar pregunta antes; la raíz cambia si
    // cambia el idioma.
    stage.setOnCloseRequest(event -> {
      if (scene.getRoot() instanceof MainView main
          && main.isWorking()
          && !CloseConfirmation.confirm(stage)) {
        event.consume();
      }
    });
    // El tamaño inicial no puede pasar del área útil de la pantalla (sin la barra de tareas).
    Rectangle2D usable = Screen.getPrimary().getVisualBounds();
    stage.setWidth(Math.max(MIN_WIDTH, Math.min(scene.getWidth(), usable.getWidth())));
    stage.setHeight(Math.max(MIN_HEIGHT, Math.min(scene.getHeight(), usable.getHeight())));
    stage.show();
  }

  /**
   * Arma la ventana con sus ViewModels. Si al guardar los ajustes cambia el idioma, la vuelve a
   * armar en el idioma nuevo y muestra los ajustes; los textos se leen al crear cada vista.
   */
  private MainView mainView(UiServices services, Scene scene, boolean showSettings) {
    Language language = Translator.language();
    SignViewModel sign = new SignViewModel(services, executor);
    currentSign = sign;
    SettingsViewModel settings = new SettingsViewModel(services, executor);
    MainView main =
        new MainView(
            sign,
            new BatchViewModel(services, executor, sign),
            new ValidationViewModel(services, executor),
            new TemplateEditorViewModel(services, executor),
            settings,
            new HistoryViewModel(services, executor),
            services.preview(),
            services.templates(),
            executor,
            uri -> getHostServices().showDocument(uri));
    if (showSettings) {
      main.showSettings();
    }
    settings
        .savedProperty()
        .addListener((observable, previous, next) -> {
          if (Translator.language() != language) {
            Platform.runLater(() -> {
              scene.setRoot(mainView(services, scene, true));
              // La ventana anterior no se vuelve a usar: su tarjeta abierta se cierra.
              sign.releaseCard();
            });
          }
        });
    return main;
  }

  /**
   * Registra los servicios antes de iniciar JavaFX; solo se puede hacer una vez.
   *
   * @param services casos de uso y servicios
   */
  public static void useServices(UiServices services) {
    if (!SERVICES.compareAndSet(null, Objects.requireNonNull(services, "services"))) {
      throw new IllegalStateException(tr("La interfaz ya se inició"));
    }
  }

  @Override
  public void stop() {
    if (executor != null) {
      executor.close();
    }
    if (currentSign != null) {
      currentSign.releaseCard();
    }
  }
}
