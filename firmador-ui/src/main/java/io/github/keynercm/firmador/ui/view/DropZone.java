package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** Zona para soltar uno o varios PDF, o elegirlos con el diálogo de archivos. */
final class DropZone extends StackPane {

  /** Tarjeta y, debajo, el contenido agregado con {@link #addBelow(Node)}. */
  private final VBox column = new VBox(18);

  DropZone(String title, String subtitle, Consumer<Path> onFile) {
    this(title, subtitle, false, files -> onFile.accept(files.getFirst()));
  }

  /**
   * Agrega un contenido debajo de la tarjeta, por ejemplo los documentos recientes.
   *
   * @param below contenido
   */
  void addBelow(Node below) {
    column.getChildren().add(below);
  }

  DropZone(String title, String subtitle, boolean multiple, Consumer<List<Path>> onFiles) {
    getStyleClass().add("drop-area");

    StackPane icon = new StackPane(Icons.icon(Icons.UPLOAD, 30, "icon"));
    icon.getStyleClass().add("drop-icon");
    icon.setMinSize(64, 64);
    icon.setMaxSize(64, 64);
    // En Inicio el título va en la banda de arriba y la tarjeta no lo repite.
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("drop-title");
    titleLabel.setVisible(title != null);
    titleLabel.setManaged(title != null);
    Label subtitleLabel = new Label(subtitle);
    subtitleLabel.getStyleClass().add("drop-subtitle");
    subtitleLabel.setWrapText(true);
    Button open =
        new Button(
            multiple ? tr("_Elegir los PDF…") : tr("_Elegir un PDF…"),
            Icons.icon(Icons.DOCUMENT, 18, "icon-on-accent"));
    open.getStyleClass().addAll("primary", "large");
    open.setOnAction(event -> {
      if (multiple) {
        choosePdfs(getScene().getWindow(), onFiles);
      } else {
        choosePdf(getScene().getWindow(), file -> onFiles.accept(List.of(file)));
      }
    });
    Label formats =
        new Label(tr("Solo archivos PDF de hasta 100 MiB · Sus documentos no salen del equipo"));
    formats.getStyleClass().add("muted-small");

    VBox card = new VBox(16, icon, titleLabel, subtitleLabel, open, formats);
    card.getStyleClass().add("drop-card");
    card.setAlignment(Pos.CENTER);
    card.setMaxSize(560, 380);
    column.getChildren().add(card);
    column.setAlignment(Pos.CENTER);
    column.setFillWidth(false);
    // Centrado cuando hay lugar; con ventanas bajas y varios recientes, se desplaza.
    ScrollPane scroll = new ScrollPane(column);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("plain-scroll");
    column.minHeightProperty().bind(scroll.heightProperty().subtract(4));
    getChildren().add(scroll);

    setOnDragOver(event -> {
      if (!pdfsFrom(event, multiple).isEmpty()) {
        event.acceptTransferModes(TransferMode.COPY);
        if (!card.getStyleClass().contains("drop-hover")) {
          card.getStyleClass().add("drop-hover");
        }
      }
      event.consume();
    });
    setOnDragExited(event -> card.getStyleClass().remove("drop-hover"));
    setOnDragDropped(event -> {
      List<Path> files = pdfsFrom(event, multiple);
      if (!files.isEmpty()) {
        onFiles.accept(files);
      }
      event.setDropCompleted(!files.isEmpty());
      card.getStyleClass().remove("drop-hover");
      event.consume();
    });
  }

  static void choosePdf(Window owner, Consumer<Path> onFile) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(tr("Elegir documento PDF"));
    chooser
        .getExtensionFilters()
        .add(new FileChooser.ExtensionFilter(tr("Documentos PDF"), "*.pdf"));
    File file = chooser.showOpenDialog(owner);
    if (file != null) {
      onFile.accept(file.toPath());
    }
  }

  static void choosePdfs(Window owner, Consumer<List<Path>> onFiles) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(tr("Elegir documentos PDF"));
    chooser
        .getExtensionFilters()
        .add(new FileChooser.ExtensionFilter(tr("Documentos PDF"), "*.pdf"));
    List<File> files = chooser.showOpenMultipleDialog(owner);
    if (files != null && !files.isEmpty()) {
      onFiles.accept(files.stream().map(File::toPath).toList());
    }
  }

  /** PDF arrastrados: uno solo, o varios si la zona los admite. */
  static List<Path> pdfsFrom(DragEvent event, boolean multiple) {
    List<File> files = event.getDragboard().getFiles();
    if (files == null || files.isEmpty() || (!multiple && files.size() != 1)) {
      return List.of();
    }
    return files.stream()
        .filter(file -> file.getName().toLowerCase(Locale.ROOT).endsWith(".pdf"))
        .map(File::toPath)
        .toList();
  }
}
