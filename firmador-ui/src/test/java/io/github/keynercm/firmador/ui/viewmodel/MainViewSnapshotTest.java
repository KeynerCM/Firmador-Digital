package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import io.github.keynercm.firmador.ui.view.MainView;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Prueba de humo de la interfaz: arma la ventana real con servicios de prueba, recorre el flujo
 * principal (abrir, leer la tarjeta, ubicar el sello, firmar y validar) y guarda capturas en {@code
 * build/ui-snapshots} para revisarlas.
 */
@EnabledIf("io.github.keynercm.firmador.ui.viewmodel.DisplayAvailable#check")
class MainViewSnapshotTest {

  private static final Path SNAPSHOTS = Path.of("build", "ui-snapshots");

  private FakeUi fake;
  private SignViewModel sign;
  private ValidationViewModel validation;
  private Stage stage;

  @BeforeAll
  static void startJavaFx() throws InterruptedException, IOException {
    FxTestSupport.start();
    Files.createDirectories(SNAPSHOTS);
  }

  @BeforeEach
  void showWindow() throws InterruptedException, ExecutionException, TimeoutException {
    fake = new FakeUi();
    UiServices services = fake.services();
    sign = new SignViewModel(services, UiExecutor.direct());
    validation = new ValidationViewModel(services, UiExecutor.direct());
    stage =
        FxTestSupport.onFxThread(() -> {
          MainView main =
              new MainView(
                  sign,
                  validation,
                  services.preview(),
                  services.templates(),
                  UiExecutor.direct(),
                  uri -> {});
          Scene scene = new Scene(main, 1180, 760);
          scene
              .getStylesheets()
              .add(
                  Objects.requireNonNull(
                          MainView.class.getResource(
                              "/io/github/keynercm/firmador/ui/firmador.css"))
                      .toExternalForm());
          Stage window = new Stage();
          window.setScene(scene);
          window.show();
          return window;
        });
    FxTestSupport.settle();
  }

  @AfterEach
  void closeWindow() throws InterruptedException, ExecutionException, TimeoutException {
    FxTestSupport.onFxThread(() -> {
      stage.close();
      return null;
    });
  }

  @Test
  void signingFlowShowsTheDocumentTheStampAndTheResult()
      throws InterruptedException, ExecutionException, TimeoutException {
    snapshot("01-inicio.png");

    run(() -> {
      sign.openDocument(FakeUi.INPUT);
      sign.readCard();
      sign.positionProperty().set("Vicepresidencia de Limón - FEITEC");
    });
    snapshot("02-documento.png");
    Button signButton = button("Firmar documento");
    assertThat(signButton.isDisabled()).isFalse();

    run(() -> {
      button("−").fire();
      button("−").fire();
      button("Ir al sello").fire();
    });
    snapshot("03-sello.png");

    run(signButton::fire);
    assertThat(sign.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    snapshot("04-firmado.png");

    fake.validationReport =
        new ValidationReport(List.of(FakeUi.check("a", true), FakeUi.check("b", false)));
    run(() -> {
      toggle("Validar").fire();
      validation.validate(Path.of("validar.pdf"));
    });
    snapshot("05-validar.png");

    assertThat(validation.signatures()).hasSize(2);
    assertThat(SNAPSHOTS.resolve("05-validar.png")).exists();
  }

  /** Regresión: el sello no se podía arrastrar (solo respondían sus píxeles opacos). */
  @Test
  void theStampCanBeDraggedWithTheMouseToAnotherPage()
      throws InterruptedException, ExecutionException, TimeoutException {
    run(() -> sign.openDocument(FakeUi.INPUT));
    assertThat(sign.stampPageProperty().get()).isEqualTo(2);

    run(() -> {
      Node stamp = root().lookup(".stamp-overlay");
      assertThat(stamp.isPickOnBounds()).isTrue();
      Bounds from = stamp.localToScene(stamp.getBoundsInLocal());
      Node firstPage = root().lookupAll(".page-card").iterator().next();
      Bounds to = firstPage.localToScene(firstPage.getBoundsInLocal());
      double startX = from.getCenterX();
      double startY = from.getCenterY();
      double endX = to.getMinX() + to.getWidth() * 0.3;
      double endY = to.getMinY() + to.getHeight() * 0.3;
      Event.fireEvent(stamp, mouse(MouseEvent.MOUSE_PRESSED, startX, startY));
      Event.fireEvent(stamp, mouse(MouseEvent.MOUSE_DRAGGED, endX, endY));
      Event.fireEvent(stamp, mouse(MouseEvent.MOUSE_RELEASED, endX, endY));
    });

    assertThat(sign.stampPageProperty().get()).isEqualTo(1);
    assertThat(sign.stampYProperty().get()).isLessThan(792 / 2.0);
  }

  private static MouseEvent mouse(EventType<MouseEvent> type, double sceneX, double sceneY) {
    return new MouseEvent(
        type,
        sceneX,
        sceneY,
        sceneX,
        sceneY,
        MouseButton.PRIMARY,
        1,
        false,
        false,
        false,
        false,
        true,
        false,
        false,
        false,
        false,
        false,
        null);
  }

  private ToggleButton toggle(String text) {
    return root().lookupAll(".toggle-button").stream()
        .filter(node -> node instanceof ToggleButton)
        .map(ToggleButton.class::cast)
        .filter(button -> button.getText().equals(text))
        .findFirst()
        .orElseThrow();
  }

  private Node root() {
    return stage.getScene().getRoot();
  }

  private Button button(String text) {
    return root().lookupAll(".button").stream()
        .filter(node -> node instanceof Button)
        .map(Button.class::cast)
        .filter(
            button -> button.getText() != null && button.getText().replace("_", "").equals(text))
        .findFirst()
        .orElseThrow();
  }

  private static void run(Runnable action)
      throws InterruptedException, ExecutionException, TimeoutException {
    FxTestSupport.onFxThread(() -> {
      action.run();
      return null;
    });
    FxTestSupport.settle();
  }

  private void snapshot(String name)
      throws InterruptedException, ExecutionException, TimeoutException {
    FxTestSupport.onFxThread(() -> {
      WritableImage image = stage.getScene().snapshot(null);
      int width = (int) image.getWidth();
      int height = (int) image.getHeight();
      BufferedImage copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
      PixelReader pixels = image.getPixelReader();
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          copy.setRGB(x, y, pixels.getArgb(x, y));
        }
      }
      try {
        ImageIO.write(copy, "png", SNAPSHOTS.resolve(name).toFile());
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      return null;
    });
  }
}
