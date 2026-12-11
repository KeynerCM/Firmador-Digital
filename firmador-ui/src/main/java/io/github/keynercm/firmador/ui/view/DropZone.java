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
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/** Zona para soltar un PDF o elegirlo con el diálogo de archivos. */
final class DropZone extends VBox {

  DropZone(String message, Consumer<Path> onFile) {
    super(14);
    getStyleClass().add("drop-zone");
    setAlignment(Pos.CENTER);
    Label title = new Label(message);
    title.getStyleClass().add("drop-title");
    Label hint = new Label("Suelte aquí un archivo PDF");
    hint.getStyleClass().add("muted");
    Button open = new Button("_Abrir PDF…");
    open.getStyleClass().add("primary");
    open.setOnAction(event -> choosePdf(onFile));
    getChildren().addAll(title, hint, open);

    setOnDragOver(event -> {
      if (pdfFrom(event) != null) {
        event.acceptTransferModes(TransferMode.COPY);
        getStyleClass().add("drop-hover");
      }
      event.consume();
    });
    setOnDragExited(event -> getStyleClass().remove("drop-hover"));
    setOnDragDropped(event -> {
      File file = pdfFrom(event);
      if (file != null) {
        onFile.accept(file.toPath());
      }
      event.setDropCompleted(file != null);
      event.consume();
    });
  }

  void choosePdf(Consumer<Path> onFile) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Abrir documento PDF");
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Documentos PDF", "*.pdf"));
    File file = chooser.showOpenDialog(getScene().getWindow());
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
