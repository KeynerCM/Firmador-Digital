package io.github.keynercm.firmador.ui.fx;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.i18n.Language;
import io.github.keynercm.firmador.domain.i18n.Translator;
import io.github.keynercm.firmador.ui.UiServices;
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
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

/**
 * Aplicación JavaFX: crea los ViewModels, la ventana y la hoja de estilos.
 *
 * <p>Vive en un paquete no exportado y abierto solo a JavaFX, que la instancia por reflexión.
 */
public final class FirmadorFxApp extends Application {

  private static final AtomicReference<UiServices> SERVICES = new AtomicReference<>();

  private FxExecutor executor;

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
    stage.setMinWidth(980);
    stage.setMinHeight(640);
    stage.setScene(scene);
    stage.show();
  }

  /**
   * Arma la ventana con sus ViewModels. Si al guardar los ajustes cambia el idioma, la vuelve a
   * armar en el idioma nuevo y muestra los ajustes; los textos se leen al crear cada vista.
   */
  private MainView mainView(UiServices services, Scene scene, boolean showSettings) {
    Language language = Translator.language();
    SignViewModel sign = new SignViewModel(services, executor);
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
            Platform.runLater(() -> scene.setRoot(mainView(services, scene, true)));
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
  }
}
