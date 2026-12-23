package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.i18n.Language;
import io.github.keynercm.firmador.domain.i18n.Translator;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import io.github.keynercm.firmador.ui.view.Fonts;
import io.github.keynercm.firmador.ui.view.MainView;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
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
  private BatchViewModel batch;
  private ValidationViewModel validation;
  private TemplateEditorViewModel editor;
  private SettingsViewModel settings;
  private Stage stage;

  @BeforeAll
  static void startJavaFx()
      throws InterruptedException, IOException, ExecutionException, TimeoutException {
    FxTestSupport.start();
    FxTestSupport.onFxThread(Fonts::load);
    Files.createDirectories(SNAPSHOTS.resolve("guia"));
    Files.createDirectories(SNAPSHOTS.resolve("rediseno"));
  }

  @BeforeEach
  void showWindow() throws InterruptedException, ExecutionException, TimeoutException {
    fake = new FakeUi();
    stage =
        FxTestSupport.onFxThread(() -> {
          Scene scene = new Scene(mainView(), 1180, 760);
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

  /** Crea los ViewModels y la ventana, en el idioma actual, como al abrir la aplicación. */
  private MainView mainView() {
    UiServices services = fake.services();
    sign = new SignViewModel(services, UiExecutor.direct());
    batch = new BatchViewModel(services, UiExecutor.direct(), sign);
    validation = new ValidationViewModel(services, UiExecutor.direct());
    editor = new TemplateEditorViewModel(services, UiExecutor.direct());
    settings = new SettingsViewModel(services, UiExecutor.direct());
    return new MainView(
        sign,
        batch,
        validation,
        editor,
        settings,
        new HistoryViewModel(services, UiExecutor.direct()),
        services.preview(),
        services.templates(),
        UiExecutor.direct(),
        uri -> {});
  }

  @AfterEach
  void closeWindow() throws InterruptedException, ExecutionException, TimeoutException {
    Translator.setLanguage(Language.SPANISH);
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

    // El botón abre el diálogo de guardar del sistema; aquí se firma con la ruta sugerida.
    run(() -> sign.sign());
    assertThat(sign.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
    snapshot("04-firmado.png");

    // Desde el resultado, el documento firmado se abre directo en Validar.
    Path signed = sign.lastSignedProperty().get();
    run(() -> button("Validar firma").fire());
    assertThat(toggle("Validar").isSelected()).isTrue();
    assertThat(validation.documentPathProperty().get()).isEqualTo(signed);
    assertThat(validation.signatures()).extracting(check -> check.id()).containsExactly("nueva");
    snapshot("19-validar-desde-resultado.png");

    fake.validationReport =
        new ValidationReport(List.of(FakeUi.check("a", true), FakeUi.check("b", false)));
    run(() -> validation.validate(Path.of("validar.pdf")));
    snapshot("05-validar.png");

    assertThat(validation.signatures()).hasSize(2);
    assertThat(SNAPSHOTS.resolve("05-validar.png")).exists();
  }

  @Test
  void batchAndDetailedValidationScreens()
      throws InterruptedException, ExecutionException, TimeoutException {
    fake.failingDocuments.put("anexo.pdf", new SigningException("Sin sello de tiempo de la TSA"));
    run(() -> {
      toggle("Lote").fire();
      sign.readCard();
      batch.addFiles(
          List.of(
              Path.of("lote", "contrato.pdf"),
              Path.of("lote", "anexo.pdf"),
              Path.of("lote", "acta.pdf")));
    });
    snapshot("06-lote.png");
    run(() -> button("Firmar 3 documentos").fire());
    snapshot("07-lote-firmado.png");
    assertThat(batch.doneProperty().get()).isEqualTo(3);

    fake.validationReport =
        new ValidationReport(
            List.of(
                detailed(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B), false)));
    fake.extendedReport =
        new ValidationReport(
            List.of(
                detailed(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA), true)));
    run(() -> {
      toggle("Validar").fire();
      validation.validate(Path.of("validar.pdf"));
    });
    snapshot("08-validar-sin-lta.png");
    assertThat(validation.canExtendBinding().get()).isTrue();

    run(() -> {
      validation.extend();
      root().lookupAll(".detail-toggle").forEach(node -> ((ToggleButton) node).fire());
    });
    snapshot("09-validar-ampliado.png");
    assertThat(validation.signatures().getFirst().isValidLongTerm()).isTrue();
  }

  private static SignatureCheck detailed(SignatureCheck check, boolean longTerm) {
    Instant signed = FakeUi.NOW;
    SignatureDetails details =
        new SignatureDetails(
            List.of(
                new CertificateInfo(
                    check.signerName(),
                    Optional.of("CPF-01-0234-0567"),
                    "CA SINPE - PERSONA FISICA v2",
                    "4f1a",
                    signed.minusSeconds(86_400L * 400),
                    signed.plusSeconds(86_400L * 700)),
                new CertificateInfo(
                    "CA SINPE - PERSONA FISICA v2",
                    Optional.empty(),
                    "CA POLITICA PERSONA FISICA - COSTA RICA v2",
                    "11",
                    signed.minusSeconds(86_400L * 3000),
                    signed.plusSeconds(86_400L * 3000))),
            true,
            true,
            true,
            new RevocationInfo(
                RevocationInfo.Status.GOOD,
                Optional.of("OCSP"),
                Optional.of(signed),
                Optional.empty()),
            longTerm
                ? List.of(
                    new TimestampInfo(TimestampInfo.Kind.SIGNATURE, signed, "TSA SINPE v3", true),
                    new TimestampInfo(
                        TimestampInfo.Kind.DOCUMENT, signed.plusSeconds(60), "TSA SINPE v3", true))
                : List.of(),
            longTerm ? Set.of() : Set.of(LaterChange.OTHER_SIGNATURES),
            List.of(),
            longTerm ? List.of() : List.of("The signature does not contain a time-stamp."));
    return new SignatureCheck(
        check.id(),
        check.signerName(),
        check.indication(),
        check.subIndication(),
        check.level(),
        check.signingTime(),
        Optional.of(details));
  }

  @Test
  void templateEditorShowsThePreviewAndCanBeUsedForSigning()
      throws InterruptedException, ExecutionException, TimeoutException {
    run(() -> {
      toggle("Plantillas").fire();
      editor.nameProperty().set("Presidencia FEITEC");
      editor.addRule();
      editor.addText();
      editor.selectedProperty().get().textProperty().set("{cargo}");
      editor.save();
    });
    Thread.sleep(400);
    FxTestSupport.settle();
    snapshot("11-plantillas.png");
    assertThat(editor.saved()).extracting(t -> t.name()).contains("Presidencia FEITEC");

    run(() -> button("Usar para firmar").fire());
    assertThat(sign.templateProperty().get().name()).isEqualTo("Presidencia FEITEC");
    assertThat(toggle("Firmar").isSelected()).isTrue();
  }

  @Test
  void settingsScreenChecksTheValuesAndSavesThem()
      throws InterruptedException, ExecutionException, TimeoutException {
    run(() -> {
      toggle("Ajustes").fire();
      toggle("En una carpeta fija").fire();
      settings.suffixProperty().set("../fuera");
    });
    snapshot("12-ajustes-error.png");
    assertThat(button("Guardar cambios").isDisabled()).isTrue();

    Path folder = Path.of("firmados").toAbsolutePath();
    run(() -> {
      settings.outputFolderProperty().set(folder);
      settings.suffixProperty().set("_firmado");
      toggle("Otra TSA").fire();
      settings.customTimestampAuthorityProperty().set("https://tsa.example.org/tsr");
      toggle("Oscuro").fire();
    });
    snapshot("13-ajustes.png");
    run(() -> button("Guardar cambios").fire());
    assertThat(root().getStyleClass()).contains("tema-oscuro");
    snapshot("14-ajustes-oscuro.png");
    run(() -> {
      toggle("Firmar").fire();
      sign.openDocument(FakeUi.INPUT);
      sign.readCard();
    });
    snapshot("15-firmar-oscuro.png");
    run(() -> {
      toggle("Validar").fire();
      fake.validationReport =
          new ValidationReport(
              List.of(
                  detailed(
                      FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA), true)));
      validation.validate(Path.of("validar.pdf"));
      root().lookupAll(".detail-toggle").forEach(node -> ((ToggleButton) node).fire());
    });
    snapshot("16-validar-oscuro.png");

    assertThat(fake.savedSettings).hasSize(1);
    assertThat(fake.savedSettings.getFirst().outputFolder()).contains(folder);
    assertThat(fake.savedSettings.getFirst().theme())
        .isEqualTo(io.github.keynercm.firmador.ui.Settings.Theme.DARK);
    assertThat(button("Guardar cambios").isDisabled()).isTrue();
  }

  /**
   * Capturas del rediseño en los dos temas y con la barra lateral compacta, para revisar cada PR
   * (artefacto de la CI, en {@code build/ui-snapshots/rediseno}).
   */
  @Test
  void redesignScreensInBothThemes()
      throws InterruptedException, ExecutionException, TimeoutException {
    for (io.github.keynercm.firmador.ui.Settings.Theme theme :
        List.of(
            io.github.keynercm.firmador.ui.Settings.Theme.LIGHT,
            io.github.keynercm.firmador.ui.Settings.Theme.DARK)) {
      String suffix =
          theme == io.github.keynercm.firmador.ui.Settings.Theme.DARK ? "oscuro" : "claro";
      run(() -> {
        settings.themeProperty().set(theme);
        settings.save();
        toggle("Firmar").fire();
      });
      resizeWindow(1180);
      javafx.scene.Node band = root().lookup(".home-band");
      assertThat(band).isNotNull();
      assertThat(band.isVisible()).isTrue();
      snapshot("rediseno/inicio-" + suffix + ".png");
      resizeWindow(900);
      snapshot("rediseno/inicio-compacto-" + suffix + ".png");
      resizeWindow(1180);
      run(() -> {
        sign.openDocument(FakeUi.INPUT);
        sign.readCard();
      });
      snapshot("rediseno/documento-" + suffix + ".png");
      run(() -> sign.closeDocument());
    }
  }

  @Test
  void aLongFileNameIsShortenedButTheChangeButtonIsNot()
      throws InterruptedException, ExecutionException, TimeoutException {
    String longName =
        "Firma este documento con un nombre muy largo que no cabe en el panel-firmado.pdf";
    run(() -> {
      sign.openDocument(Path.of("docs", longName));
      sign.readCard();
    });
    Button change = button("Cambiar");
    double shown = FxTestSupport.onFxThread(change::getWidth);
    double needed = FxTestSupport.onFxThread(() -> change.prefWidth(-1));
    Label name =
        FxTestSupport.onFxThread(() ->
            root().lookupAll(".strong").stream()
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .filter(label -> longName.equals(label.getText()))
                .findFirst()
                .orElseThrow());

    assertThat(shown).isGreaterThanOrEqualTo(needed - 0.5);
    assertThat(FxTestSupport.onFxThread(() -> name.getTooltip().getText())).isEqualTo(longName);
    snapshot("rediseno/nombre-largo.png");
  }

  /**
   * Capturas de la guía de usuario ({@code docs/guia}), en tema claro y con los datos ficticios de
   * {@link FakeUi}. Para actualizarlas se copian de {@code build/ui-snapshots/guia}.
   */
  @Test
  void userGuideScreenshots() throws InterruptedException, ExecutionException, TimeoutException {
    run(() -> {
      settings.themeProperty().set(io.github.keynercm.firmador.ui.Settings.Theme.LIGHT);
      settings.save();
    });
    snapshot("guia/01-inicio.png");

    run(() -> {
      sign.openDocument(FakeUi.INPUT);
      sign.readCard();
      sign.positionProperty().set("Presidencia");
    });
    snapshot("guia/02-firmar.png");
    run(() -> sign.sign());
    snapshot("guia/03-firmado.png");

    fake.failingDocuments.put("anexo.pdf", new SigningException("Sin sello de tiempo de la TSA"));
    run(() -> {
      toggle("Lote").fire();
      batch.addFiles(
          List.of(
              Path.of("lote", "contrato.pdf"),
              Path.of("lote", "anexo.pdf"),
              Path.of("lote", "acta.pdf")));
      button("Firmar 3 documentos").fire();
    });
    snapshot("guia/04-lote.png");

    run(() -> {
      toggle("Plantillas").fire();
      editor.nameProperty().set("Presidencia");
      editor.addRule();
      editor.addText();
      editor.selectedProperty().get().textProperty().set("{cargo}");
      editor.save();
    });
    Thread.sleep(400);
    FxTestSupport.settle();
    snapshot("guia/05-plantillas.png");

    fake.validationReport =
        new ValidationReport(
            List.of(
                detailed(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B), false)));
    fake.extendedReport =
        new ValidationReport(
            List.of(
                detailed(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA), true)));
    run(() -> {
      toggle("Validar").fire();
      validation.validate(Path.of("validar.pdf"));
    });
    snapshot("guia/06-validar-sin-lta.png");
    run(() -> {
      validation.extend();
      root().lookupAll(".detail-toggle").forEach(node -> ((ToggleButton) node).fire());
    });
    snapshot("guia/07-validar-detalle.png");

    // Rutas ficticias: las firmas de la prueba se guardaron en la carpeta real del proyecto.
    fake.history.clear();
    guideRecord("Convenio de cooperación", 0, true);
    guideRecord("Acta de la sesión 12", 1, true);
    guideRecord("Constancia de notas", 3, false);
    run(() -> toggle("Historial").fire());
    snapshot("guia/08-historial.png");
    run(() -> toggle("Ajustes").fire());
    snapshot("guia/09-ajustes.png");
    run(() ->
        root().lookupAll(".plain-scroll").stream()
            .filter(node -> node.getParent().getClass().getSimpleName().equals("SettingsView"))
            .map(ScrollPane.class::cast)
            .forEach(scroll -> scroll.setVvalue(0.6)));
    snapshot("guia/10-ajustes-tarjeta.png");

    assertThat(SNAPSHOTS.resolve("guia/09-ajustes.png")).exists();
  }

  private void guideRecord(String name, int daysAgo, boolean intact) {
    String signed = "C:\\Users\\ana\\Documentos\\Firmados\\" + name + "-firmado.pdf";
    String fileName = String.valueOf(Path.of(signed).getFileName());
    fake.history.add(
        new io.github.keynercm.firmador.domain.SigningRecord(
            FakeUi.NOW.minusSeconds(86_400L * daysAgo),
            name + ".pdf",
            "C:\\Users\\ana\\Documentos\\" + name + ".pdf",
            signed,
            intact ? FakeUi.pdf(fileName).sha256() : "e".repeat(64),
            "Ana Pérez"));
  }

  @Test
  void theWholeWindowCanBeShownInEnglish()
      throws InterruptedException, ExecutionException, TimeoutException {
    Translator.setLanguage(Language.ENGLISH);
    run(() -> stage.getScene().setRoot(mainView()));
    snapshot("en-01-sign.png");

    run(() -> {
      sign.openDocument(FakeUi.INPUT);
      sign.readCard();
    });
    snapshot("en-02-document.png");
    assertThat(button("Sign document")).isNotNull();
    assertThat(sign.statusProperty().get().message()).isEqualTo("Signing certificate ready.");

    run(() -> {
      toggle("Validate").fire();
      fake.validationReport =
          new ValidationReport(
              List.of(
                  detailed(FakeUi.check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B), false),
                  detailed(
                      FakeUi.check("b", Indication.TOTAL_PASSED, SignatureLevel.B_LTA), true)));
      validation.validate(Path.of("validar.pdf"));
      root().lookupAll(".detail-toggle").forEach(node -> ((ToggleButton) node).fire());
    });
    snapshot("en-03-validate.png");
    assertThat(validation.statusProperty().get().message())
        .isEqualTo("1 of 2 signatures are valid long term.");

    run(() -> toggle("Batch").fire());
    snapshot("en-04-batch.png");
    run(() -> toggle("Templates").fire());
    snapshot("en-05-templates.png");
    run(() -> toggle("History").fire());
    snapshot("en-06-history.png");
    run(() -> toggle("Settings").fire());
    snapshot("en-07-settings.png");
    assertThat(toggle("English")).isNotNull();
    assertThat(toggle("Español")).isNotNull();
  }

  @Test
  void historyListsSignaturesAndOpensOneInValidar()
      throws InterruptedException, ExecutionException, TimeoutException {
    run(() -> {
      sign.openDocument(FakeUi.INPUT);
      sign.readCard();
      sign.sign();
    });
    Path signed = FakeUi.INPUT.resolveSibling("constancia-firmado.pdf").toAbsolutePath();
    fake.history.add(
        new io.github.keynercm.firmador.domain.SigningRecord(
            FakeUi.NOW.minusSeconds(86_400),
            "Acta de la sesión 12.pdf",
            Path.of("actas", "Acta de la sesión 12.pdf").toAbsolutePath().toString(),
            Path.of("actas", "Acta de la sesión 12-firmado.pdf").toAbsolutePath().toString(),
            "e".repeat(64),
            "Ana Pérez"));
    fake.missingFiles.add(Path.of("actas", "Acta de la sesión 12-firmado.pdf").toAbsolutePath());

    run(() -> toggle("Historial").fire());
    snapshot("17-historial.png");
    assertThat(fake.history).hasSize(2);

    run(() -> button("Validar").fire());
    assertThat(toggle("Validar").isSelected()).isTrue();
    assertThat(signed.getFileName()).isNotNull();

    run(() -> {
      settings.keepHistoryProperty().set(false);
      settings.save();
      toggle("Historial").fire();
    });
    snapshot("18-historial-desactivado.png");

    // En ventanas angostas la barra lateral queda en íconos; cada sección conserva su texto para
    // el lector de pantalla y lo muestra al pasar el puntero.
    resizeWindow(900);
    javafx.scene.layout.Region sidebar =
        FxTestSupport.onFxThread(() -> (javafx.scene.layout.Region) root().lookup(".sidebar"));
    assertThat(FxTestSupport.onFxThread(() -> List.copyOf(sidebar.getStyleClass())))
        .contains("compact");
    assertThat(FxTestSupport.onFxThread(sidebar::getWidth)).isLessThanOrEqualTo(64);
    assertThat(toggle("Historial").getContentDisplay())
        .isEqualTo(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
    assertThat(toggle("Historial").getAccessibleText()).isEqualTo("Historial");
    assertThat(toggle("Historial").getTooltip()).isNotNull();
  }

  @Test
  void theTemplateMenuOffersTheSavedTemplatesInFirmarAndLote()
      throws InterruptedException, ExecutionException, TimeoutException {
    fake.savedTemplates.put("Acta", FakeUi.template("Acta", 200, 50));
    fake.savedTemplates.put("Presidencia FEITEC", FakeUi.template("Presidencia FEITEC", 180, 60));
    run(() -> {
      editor.refresh();
      sign.openDocument(FakeUi.INPUT);
      sign.readCard();
    });
    javafx.scene.control.MenuButton menu =
        (javafx.scene.control.MenuButton) root().lookup(".template-menu");
    assertThat(menu.getText()).isEqualTo("Plantilla: Predeterminada");

    run(menu::show);
    snapshot("20-menu-plantillas.png");
    assertThat(menu.getItems())
        .extracting(javafx.scene.control.MenuItem::getText)
        .contains("Predeterminada", "Acta", "Presidencia FEITEC", "Desde un archivo…");

    run(() -> {
      menu.getItems().stream()
          .filter(item -> "Presidencia FEITEC".equals(item.getText()))
          .findFirst()
          .orElseThrow()
          .fire();
      menu.hide();
    });
    assertThat(sign.templateProperty().get().name()).isEqualTo("Presidencia FEITEC");
    assertThat(fake.rememberedTemplate).isEqualTo("Presidencia FEITEC");
    assertThat(menu.getText()).isEqualTo("Plantilla: Presidencia FEITEC");

    run(() -> {
      menu.getItems().stream()
          .filter(item -> "Crear o editar plantillas…".equals(item.getText()))
          .findFirst()
          .orElseThrow()
          .fire();
    });
    assertThat(toggle("Plantillas").isSelected()).isTrue();
  }

  @Test
  void theStartScreenListsTheRecentlySignedDocuments()
      throws InterruptedException, ExecutionException, TimeoutException {
    javafx.scene.Node panel = root().lookup(".recent-documents");
    assertThat(panel.isVisible()).isFalse();

    for (String name : List.of("Acta 12", "Contrato de alquiler", "Constancia de notas")) {
      Path signed = Path.of("firmados", name + "-firmado.pdf").toAbsolutePath();
      fake.history.add(
          new io.github.keynercm.firmador.domain.SigningRecord(
              FakeUi.NOW,
              name + ".pdf",
              Path.of("originales", name + ".pdf").toAbsolutePath().toString(),
              signed.toString(),
              FakeUi.pdf(name + "-firmado.pdf").sha256(),
              "Ana Pérez"));
    }
    fake.missingFiles.add(Path.of("firmados", "Acta 12-firmado.pdf").toAbsolutePath());
    run(() -> {
      toggle("Historial").fire();
      toggle("Firmar").fire();
    });
    snapshot("21-recientes.png");

    assertThat(panel.isVisible()).isTrue();
    assertThat(((javafx.scene.Parent) panel).lookupAll(".recent-row")).hasSize(3);
    run(() -> button("Ver el historial").fire());
    assertThat(toggle("Historial").isSelected()).isTrue();
  }

  /** Zoom con el panel táctil (llega como Ctrl + rueda) y desplazamiento lateral al acercar. */
  @Test
  void touchpadZoomKeepsThePointAndAllowsMovingSideways()
      throws InterruptedException, ExecutionException, TimeoutException {
    run(() -> sign.openDocument(FakeUi.INPUT));
    double[] before = new double[1];
    run(() -> {
      ScrollPane canvas = (ScrollPane) root().lookup(".document-canvas");
      before[0] = scaleOf(canvas);
      Bounds view = canvas.localToScene(canvas.getBoundsInLocal());
      for (int step = 0; step < 12; step++) {
        Event.fireEvent(
            canvas,
            new ScrollEvent(
                ScrollEvent.SCROLL,
                view.getCenterX(),
                view.getCenterY(),
                view.getCenterX(),
                view.getCenterY(),
                false,
                true,
                false,
                false,
                false,
                false,
                0,
                40,
                0,
                40,
                ScrollEvent.HorizontalTextScrollUnits.NONE,
                0,
                ScrollEvent.VerticalTextScrollUnits.NONE,
                0,
                0,
                null));
      }
    });
    run(() -> {
      ScrollPane canvas = (ScrollPane) root().lookup(".document-canvas");
      assertThat(scaleOf(canvas)).isGreaterThan(before[0] * 1.5);
      assertThat(canvas.getContent().getBoundsInLocal().getWidth())
          .isGreaterThan(canvas.getViewportBounds().getWidth());
      canvas.setHvalue(1);
      assertThat(canvas.getHvalue()).isEqualTo(1);
    });
    snapshot("10-zoom.png");
  }

  private static double scaleOf(ScrollPane canvas) {
    javafx.scene.Node page = canvas.getContent().lookup(".page-card");
    return page.getBoundsInLocal().getWidth() / FakeUi.LETTER.width();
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

  @Test
  void draggingTheStampShowsTheAlignmentGuidesUntilItIsReleased()
      throws InterruptedException, ExecutionException, TimeoutException {
    run(() -> sign.openDocument(FakeUi.INPUT));
    run(() -> button("Ir al sello").fire());
    Bounds[] page = new Bounds[1];
    double[] scale = new double[1];
    double[] end = new double[2];

    run(() -> {
      Node stamp = root().lookup(".stamp-overlay");
      Bounds from = stamp.localToScene(stamp.getLayoutBounds());
      Node secondPage = new ArrayList<>(root().lookupAll(".page-card")).get(1);
      // Sin la sombra de la hoja, que agranda sus límites visuales.
      page[0] = secondPage.localToScene(secondPage.getLayoutBounds());
      scale[0] = page[0].getWidth() / FakeUi.LETTER.width();
      // Se suelta cerca del margen izquierdo y del centro vertical, sin llegar a ellos.
      double left = page[0].getMinX() + (36 + 3) * scale[0];
      double top = page[0].getMinY() + (396 - 35 + 2) * scale[0];
      end[0] = from.getCenterX() + left - from.getMinX();
      end[1] = from.getCenterY() + top - from.getMinY();
      Event.fireEvent(stamp, mouse(MouseEvent.MOUSE_PRESSED, from.getCenterX(), from.getCenterY()));
      Event.fireEvent(stamp, mouse(MouseEvent.MOUSE_DRAGGED, end[0], end[1]));
    });
    snapshot("22-guias.png");

    assertThat(sign.stampXProperty().get()).isEqualTo(36);
    assertThat(sign.stampYProperty().get()).isEqualTo(396 - 35);
    List<Node> guides = new ArrayList<>(root().lookupAll(".stamp-guide"));
    assertThat(guides).hasSize(2).allMatch(Node::isVisible);
    Bounds vertical =
        guides.stream()
            .map(guide -> guide.localToScene(guide.getBoundsInLocal()))
            .filter(bounds -> bounds.getHeight() > bounds.getWidth())
            .findFirst()
            .orElseThrow();
    assertThat(vertical.getCenterX()).isCloseTo(page[0].getMinX() + 36 * scale[0], within(1.5));

    run(() -> {
      Node stamp = root().lookup(".stamp-overlay");
      Event.fireEvent(stamp, mouse(MouseEvent.MOUSE_RELEASED, end[0], end[1]));
    });
    assertThat(guides).noneMatch(Node::isVisible);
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
        .filter(button -> text.equals(button.getText()))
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

  /**
   * Cambia el ancho de la ventana y espera a que llegue a la escena: Windows lo aplica en un ciclo
   * aparte, y hasta entonces la escena conserva el ancho anterior.
   */
  private void resizeWindow(double width)
      throws InterruptedException, ExecutionException, TimeoutException {
    double border = FxTestSupport.onFxThread(() -> stage.getWidth() - stage.getScene().getWidth());
    run(() -> stage.setWidth(width));
    for (int i = 0; i < 50; i++) {
      double scene = FxTestSupport.onFxThread(() -> stage.getScene().getWidth());
      if (Math.abs(scene - (width - border)) < 1) {
        break;
      }
      Thread.sleep(40);
    }
    FxTestSupport.settle();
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
