package io.github.keynercm.firmador.ui.view;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** Zona para soltar un PDF o elegirlo con el diálogo de archivos. */
final class DropZone extends StackPane {

  DropZone(String title, String subtitle, Consumer<Path> onFile) {
    getStyleClass().add("drop-area");

    StackPane icon = new StackPane(Icons.icon(Icons.UPLOAD, 34, "icon-on-accent"));
    icon.getStyleClass().add("drop-icon");
    icon.setMinSize(76, 76);
    icon.setMaxSize(76, 76);
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("drop-title");
    Label subtitleLabel = new Label(subtitle);
    subtitleLabel.getStyleClass().add("drop-subtitle");
    subtitleLabel.setWrapText(true);
    Button open = new Button("_Elegir un PDF…", Icons.icon(Icons.DOCUMENT, 18, "icon-on-accent"));
    open.getStyleClass().addAll("primary", "large");
    open.setOnAction(event -> choosePdf(getScene().getWindow(), onFile));
    Label formats =
        new Label("Solo archivos PDF de hasta 100 MB · Sus documentos no salen del equipo");
    formats.getStyleClass().add("muted-small");

    VBox card = new VBox(16, icon, titleLabel, subtitleLabel, open, formats);
    card.getStyleClass().add("drop-card");
    card.setAlignment(Pos.CENTER);
    card.setMaxSize(560, 380);
    getChildren().add(card);

    setOnDragOver(event -> {
      if (pdfFrom(event) != null) {
        event.acceptTransferModes(TransferMode.COPY);
        if (!card.getStyleClass().contains("drop-hover")) {
          card.getStyleClass().add("drop-hover");
        }
      }
      event.consume();
    });
    setOnDragExited(event -> card.getStyleClass().remove("drop-hover"));
    setOnDragDropped(event -> {
      File file = pdfFrom(event);
      if (file != null) {
        onFile.accept(file.toPath());
      }
      event.setDropCompleted(file != null);
      card.getStyleClass().remove("drop-hover");
      event.consume();
    });
  }

  static void choosePdf(Window owner, Consumer<Path> onFile) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Elegir documento PDF");
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Documentos PDF", "*.pdf"));
    File file = chooser.showOpenDialog(owner);
    if (file != null) {
      onFile.accept(file.toPath());
    }
  }

  private static File pdfFrom(DragEvent event) {
    List<File> files = event.getDragboard().getFiles();
    if (files == null || files.size() != 1) {
      return null;
    }
    File file = files.getFirst();
    return file.getName().toLowerCase(Locale.ROOT).endsWith(".pdf") ? file : null;
  }
}
