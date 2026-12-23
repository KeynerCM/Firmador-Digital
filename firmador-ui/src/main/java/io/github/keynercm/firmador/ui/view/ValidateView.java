package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import io.github.keynercm.firmador.ui.viewmodel.Status;
import io.github.keynercm.firmador.ui.viewmodel.ValidationViewModel;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Pantalla de validación: documento validado, veredicto global, una tarjeta por firma con su
 * detalle (como el informe de GAUDI), exportación del informe y ampliación a largo plazo.
 */
final class ValidateView extends StackPane {

  private final ValidationViewModel model;
  private final VBox results = new VBox(12);

  ValidateView(ValidationViewModel model, Consumer<String> openUri) {
    this.model = model;
    getStyleClass().add("validate-view");

    DropZone dropZone =
        new DropZone(
            tr("Valide un documento firmado"),
            tr(
                "Compruebe quién firmó, cuándo, si el documento cambió después y si la firma conserva"
                    + " su validez a largo plazo."),
            model::validate);
    dropZone
        .visibleProperty()
        .bind(model.validationProperty().isNull().and(model.busyProperty().not()));

    StatusLabel summary = new StatusLabel(model.statusProperty());
    summary.getStyleClass().add("summary");
    summary.setMaxWidth(Double.MAX_VALUE);
    summary
        .visibleProperty()
        .bind(model.statusProperty().map(status -> status.kind() != Status.Kind.IDLE));
    summary.managedProperty().bind(summary.visibleProperty());

    model.signatures().addListener((ListChangeListener<SignatureCheck>) change -> refresh());

    VBox column = new VBox(16, documentBar(), summary, savedRow(openUri), extendBanner(), results);
    column.setPadding(new Insets(24));
    column.setMaxWidth(920);
    StackPane center = new StackPane(column);
    StackPane.setAlignment(column, Pos.TOP_CENTER);
    ScrollPane scroll = new ScrollPane(center);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("plain-scroll");
    scroll.visibleProperty().bind(dropZone.visibleProperty().not());

    getChildren()
        .addAll(scroll, dropZone, Overlays.busy(model.busyProperty(), model.statusProperty()));
  }

  private Node documentBar() {
    Label name = new Label();
    name.getStyleClass().add("strong");
    name.textProperty()
        .bind(model.validationProperty().map(DocumentValidation::documentName).orElse(""));
    Label hash = new Label();
    hash.getStyleClass().add("muted-small");
    hash.textProperty()
        .bind(
            model
                .validationProperty()
                .map(validation ->
                    tr(
                        "SHA-256 %s… · %s · validado el %s",
                        validation.sha256().substring(0, 16),
                        count(validation.report().signatures().size()),
                        time(validation.validatedAt())))
                .orElse(""));

    MenuButton export = new MenuButton(tr("Exportar informe"));
    export.setGraphic(Icons.icon(Icons.DOWNLOAD, 16, "icon-primary"));
    export.getStyleClass().add("export-button");
    for (ReportFormat format : model.reportFormats()) {
      MenuItem item = new MenuItem(format.description() + " (." + format.extension() + ")…");
      item.setOnAction(event -> chooseReportFile(format));
      export.getItems().add(item);
    }
    export.disableProperty().bind(model.validationProperty().isNull());

    Button other = new Button(tr("Validar otro…"));
    other.setOnAction(event -> DropZone.choosePdf(getScene().getWindow(), model::validate));

    HBox bar =
        new HBox(
            12,
            Icons.icon(Icons.DOCUMENT, 26, "icon-primary"),
            new VBox(2, name, hash),
            spacer(),
            export,
            other);
    bar.setAlignment(Pos.CENTER_LEFT);
    bar.getStyleClass().add("doc-bar");
    return bar;
  }

  private Node savedRow(Consumer<String> openUri) {
    Label saved = new Label();
    saved.getStyleClass().add("muted");
    saved
        .textProperty()
        .bind(
            model
                .lastSavedProperty()
                .map(path -> tr("Guardado como %s", path.getFileName()))
                .orElse(""));
    Button open = new Button(tr("Abrir"));
    open.getStyleClass().add("link-button");
    open.setMinWidth(Region.USE_PREF_SIZE);
    open.setOnAction(event -> Overlays.openPath(model.lastSavedProperty().get(), false, openUri));
    Button folder = new Button(tr("Mostrar carpeta"));
    folder.getStyleClass().add("link-button");
    folder.setMinWidth(Region.USE_PREF_SIZE);
    folder.setOnAction(event -> Overlays.openPath(model.lastSavedProperty().get(), true, openUri));
    saved.setMinWidth(0);
    HBox row = new HBox(6, Icons.icon(Icons.FOLDER, 16, "icon-muted"), saved, open, folder);
    row.setAlignment(Pos.CENTER_LEFT);
    row.visibleProperty().bind(model.lastSavedProperty().isNotNull());
    row.managedProperty().bind(row.visibleProperty());
    return row;
  }

  private Node extendBanner() {
    StackPane icon = new StackPane(Icons.icon(Icons.CLOCK, 20, "icon-on-accent"));
    icon.getStyleClass().addAll("result-icon", "result-icon-warn");
    icon.setMinSize(40, 40);
    icon.setMaxSize(40, 40);
    Label title = new Label(tr("Hay firmas sin garantía de validez en el tiempo"));
    title.getStyleClass().add("strong");
    Label text =
        new Label(
            tr(
                "Puede ampliarlas a largo plazo (PAdES-BASELINE-LTA) sin usar su tarjeta: se agregan"
                    + " sellos de tiempo de la TSA configurada y los datos de validación. Se guarda una copia"
                    + " donde usted elija (por defecto con el sufijo -lta) y el original no cambia."));
    text.getStyleClass().add("muted");
    text.setWrapText(true);
    Button extend =
        new Button(tr("Ampliar a largo plazo"), Icons.icon(Icons.SHIELD, 16, "icon-on-accent"));
    extend.getStyleClass().add("primary");
    extend.setOnAction(event ->
        SaveDialogs.choosePdf(
                getScene().getWindow(),
                tr("Guardar el documento ampliado a largo plazo"),
                model.suggestedExtendedPath())
            .ifPresent(model::extend));
    extend.setMinWidth(Region.USE_PREF_SIZE);
    VBox texts = new VBox(4, title, text);
    HBox.setHgrow(texts, Priority.ALWAYS);
    HBox banner = new HBox(14, icon, texts, extend);
    banner.setAlignment(Pos.CENTER_LEFT);
    banner.getStyleClass().add("extend-banner");
    banner.visibleProperty().bind(model.canExtendBinding());
    banner.managedProperty().bind(banner.visibleProperty());
    return banner;
  }

  private void chooseReportFile(ReportFormat format) {
    // Junto al documento validado, con el nombre sugerido; si no hay carpeta, solo el nombre.
    Path name = Path.of(model.suggestedReportName(format));
    Path suggested =
        Optional.ofNullable(model.documentPathProperty().get())
            .map(document -> document.toAbsolutePath().getParent())
            .map(folder -> folder.resolve(name))
            .orElse(name);
    SaveDialogs.chooseFile(
            getScene().getWindow(),
            tr("Guardar informe de validación"),
            suggested,
            format.description(),
            format.extension())
        .ifPresent(path -> model.exportReport(format, path));
  }

  private void refresh() {
    List<SignatureCheck> signatures = model.signatures();
    results.getChildren().clear();
    for (int i = 0; i < signatures.size(); i++) {
      results.getChildren().add(card(signatures.get(i), i + 1, signatures.size()));
    }
  }

  private static Node card(SignatureCheck check, int number, int total) {
    String tone =
        switch (check.verdict()) {
          case VALID_LONG_TERM -> "ok";
          case VALID_SHORT_TERM, INDETERMINATE -> "warn";
          case INVALID -> "error";
        };
    String iconPath =
        switch (check.verdict()) {
          case VALID_LONG_TERM -> Icons.CHECK;
          case VALID_SHORT_TERM -> Icons.CLOCK;
          case INDETERMINATE -> Icons.WARNING;
          case INVALID -> Icons.CLOSE;
        };
    StackPane icon = new StackPane(Icons.icon(iconPath, 20, "icon-on-accent"));
    icon.getStyleClass().addAll("result-icon", "result-icon-" + tone);
    icon.setMinSize(40, 40);
    icon.setMaxSize(40, 40);

    Label name = new Label(StampValues.displayName(check.signerName()));
    name.getStyleClass().add("signer");
    Label verdict = new Label(check.verdict().description());
    verdict.getStyleClass().addAll("verdict", "verdict-" + tone);
    verdict.setWrapText(true);
    Label line = new Label(summaryLine(check));
    line.getStyleClass().add("muted");
    line.setWrapText(true);
    Label position = new Label(tr("Firma %d de %d", number, total));
    position.getStyleClass().add("muted-small");

    VBox texts = new VBox(4, name, verdict, line);
    if (check.details().map(SignatureDetails::hasSuspiciousChanges).orElse(false)) {
      Label warning =
          new Label(
              tr(
                  "Atención: el documento tuvo cambios después de esta firma que pueden alterar lo"
                      + " que se ve. Revise el detalle."));
      warning.getStyleClass().add("change-warning");
      warning.setGraphic(Icons.icon(Icons.WARNING, 14, "icon-warn"));
      warning.setWrapText(true);
      texts.getChildren().add(warning);
    }
    HBox.setHgrow(texts, Priority.ALWAYS);
    HBox header = new HBox(14, icon, texts, position);
    header.setAlignment(Pos.TOP_LEFT);

    VBox card = new VBox(12, header);
    card.getStyleClass().addAll("result-card", "result-" + tone);
    check
        .details()
        .ifPresent(details -> {
          GridPane grid = detailGrid(check, details);
          grid.setVisible(false);
          grid.setManaged(false);
          ToggleButton toggle =
              new ToggleButton(
                  tr("Ver detalle"), Icons.icon(Icons.CHEVRON_DOWN, 14, "icon-primary"));
          toggle.getStyleClass().add("detail-toggle");
          toggle
              .selectedProperty()
              .addListener((observable, previous, shown) -> {
                grid.setVisible(shown);
                grid.setManaged(shown);
                toggle.setText(shown ? tr("Ocultar detalle") : tr("Ver detalle"));
              });
          card.getChildren().addAll(toggle, grid);
        });
    return card;
  }

  private static String summaryLine(SignatureCheck check) {
    String level =
        check
            .level()
            .map(value -> "PAdES-BASELINE-" + value.name().substring(2))
            .orElse(tr("no PAdES"));
    Optional<Instant> certified = check.details().flatMap(SignatureDetails::certifiedTime);
    return certified
        .map(at -> tr("Nivel %s · Hora certificada %s", level, time(at)))
        .orElseGet(() ->
            check
                .signingTime()
                .map(at -> tr("Nivel %s · Hora declarada %s (sin sello)", level, time(at)))
                .orElse(tr("Nivel %s", level)));
  }

  private static GridPane detailGrid(SignatureCheck check, SignatureDetails details) {
    GridPane grid = new GridPane(14, 8);
    grid.getStyleClass().add("detail-grid");
    ColumnConstraints labels = new ColumnConstraints();
    labels.setMinWidth(150);
    ColumnConstraints values = new ColumnConstraints();
    values.setHgrow(Priority.ALWAYS);
    grid.getColumnConstraints().addAll(labels, values);

    int row = 0;
    Optional<CertificateInfo> signer = details.signer();
    if (signer.flatMap(CertificateInfo::holderId).isPresent()) {
      row = add(grid, row, tr("Identificación"), signer.flatMap(CertificateInfo::holderId).get());
    }
    row =
        add(
            grid,
            row,
            tr("Resultado técnico"),
            check.indication().name() + check.subIndication().map(sub -> " / " + sub).orElse(""));
    row =
        add(
            grid,
            row,
            tr("Hora declarada"),
            check.signingTime().map(ValidateView::time).orElse(tr("No declarada por el firmante")));
    row =
        add(
            grid,
            row,
            tr("Hora certificada"),
            details
                .certifiedTime()
                .map(ValidateView::time)
                .orElse(
                    details.timestamps().isEmpty()
                        ? tr("Sin sello de tiempo: no hay prueba de cuándo se firmó")
                        : tr(
                            "Ningún sello de tiempo es válido: no hay prueba confiable de cuándo se"
                                + " firmó")));
    if (signer.isPresent()) {
      CertificateInfo certificate = signer.get();
      row =
          add(
              grid,
              row,
              tr("Certificado"),
              tr(
                  "Emitido por %s · vigente del %s al %s",
                  certificate.issuerName(),
                  date(certificate.notBefore()),
                  date(certificate.notAfter())));
    }
    row =
        add(
            grid,
            row,
            tr("Cadena de confianza"),
            details.chainTrusted()
                ? tr("Llega a una raíz de confianza")
                : tr("No llega a una raíz de confianza"));
    row =
        add(
            grid,
            row,
            tr("Integridad"),
            details.signatureIntact() && details.signedDataIntact()
                ? tr("La firma y el contenido firmado están intactos")
                : details.signedDataIntact()
                    ? tr("El valor de la firma no corresponde al certificado")
                    : tr("El contenido firmado fue alterado o no se encontró"));
    row =
        add(
            grid,
            row,
            tr("Revocación"),
            details.revocation().status().description()
                + details.revocation().source().map(source -> tr(" · según %s", source)).orElse("")
                + details.revocation().producedAt().map(at -> tr(" del %s", time(at))).orElse(""));
    row =
        add(
            grid,
            row,
            tr("Sellos de tiempo"),
            details.timestamps().isEmpty()
                ? tr("Ninguno")
                : String.join(
                    "\n", details.timestamps().stream().map(ValidateView::describe).toList()));
    row =
        add(
            grid,
            row,
            tr("Cambios posteriores"),
            details.laterChanges().isEmpty()
                ? tr("Ninguno: el documento no cambió después de esta firma")
                : String.join(
                    "\n", details.laterChanges().stream().map(LaterChange::description).toList()));
    if (!details.errors().isEmpty()) {
      row = add(grid, row, tr("Errores (DSS)"), String.join("\n", details.errors()));
    }
    if (!details.warnings().isEmpty()) {
      add(grid, row, tr("Advertencias (DSS)"), String.join("\n", details.warnings()));
    }
    return grid;
  }

  private static String describe(TimestampInfo timestamp) {
    return timestamp.kind().description()
        + " · "
        + time(timestamp.productionTime())
        + " · "
        + timestamp.producer()
        + (timestamp.valid() ? "" : tr(" · no válido"));
  }

  private static int add(GridPane grid, int row, String label, String value) {
    Label key = new Label(label);
    key.getStyleClass().add("detail-label");
    key.setMinWidth(Region.USE_PREF_SIZE);
    Label text = new Label(value);
    text.getStyleClass().add("detail-value");
    text.setWrapText(true);
    grid.addRow(row, key, text);
    GridPane.setValignment(key, javafx.geometry.VPos.TOP);
    return row + 1;
  }

  private static String count(int signatures) {
    return signatures == 1 ? tr("1 firma") : tr("%d firmas", signatures);
  }

  /** Fecha y hora en el formato del idioma actual. */
  private static String time(Instant instant) {
    return DateTimeFormatter.ofPattern(tr("dd/MM/yyyy HH:mm:ss"), Locale.ROOT)
        .withZone(ZoneId.systemDefault())
        .format(instant);
  }

  /** Fecha en el formato del idioma actual. */
  private static String date(Instant instant) {
    return DateTimeFormatter.ofPattern(tr("dd/MM/yyyy"), Locale.ROOT)
        .withZone(ZoneId.systemDefault())
        .format(instant);
  }

  private static Region spacer() {
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    return spacer;
  }
}
