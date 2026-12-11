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
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TabPane;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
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
      button("Ir al sello").fire();
      zoom().setValue(50);
    });
    assertThat(sign.currentPageProperty().get()).isEqualTo(sign.stampPageProperty().get());
    snapshot("03-sello.png");

    run(signButton::fire);
    assertThat(sign.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    snapshot("04-firmado.png");

    fake.validationReport =
        new ValidationReport(List.of(FakeUi.check("a", true), FakeUi.check("b", false)));
    run(() -> {
      ((TabPane) root().lookup(".tab-pane")).getSelectionModel().select(1);
      validation.validate(Path.of("validar.pdf"));
    });
    snapshot("05-validar.png");

    assertThat(validation.signatures()).hasSize(2);
    assertThat(SNAPSHOTS.resolve("05-validar.png")).exists();
  }

  private Node root() {
    return stage.getScene().getRoot();
  }

  private Button button(String text) {
    return root().lookupAll(".button").stream()
        .filter(node -> node instanceof Button)
        .map(Button.class::cast)
        .filter(button -> button.getText().replace("_", "").equals(text))
        .findFirst()
        .orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private ComboBox<Integer> zoom() {
    return root().lookupAll(".combo-box").stream()
        .map(node -> (ComboBox<Object>) node)
        .filter(combo -> combo.getItems().contains(50))
        .map(combo -> (ComboBox<Integer>) (ComboBox<?>) combo)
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
