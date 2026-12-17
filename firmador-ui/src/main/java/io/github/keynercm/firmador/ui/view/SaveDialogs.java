package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** Diálogos del sistema para elegir dónde guardar, con la sugerencia ya puesta. */
final class SaveDialogs {

  private SaveDialogs() {}

  /**
   * Pide dónde guardar un PDF. El diálogo del sistema pregunta si se quiere reemplazar un archivo
   * existente.
   *
   * @param owner ventana dueña
   * @param title título del diálogo
   * @param suggested ruta sugerida (carpeta y nombre); puede ser nula
   * @return la ruta elegida, terminada en {@code .pdf}, o vacío si se canceló
   */
  static Optional<Path> choosePdf(Window owner, String title, Path suggested) {
    return chooseFile(owner, title, suggested, tr("Documentos PDF"), "pdf");
  }

  /**
   * Pide dónde guardar un archivo de un tipo. El diálogo del sistema pregunta si se quiere
   * reemplazar un archivo existente; si la persona escribió el nombre sin la extensión y con ella
   * ya existe un archivo (o un enlace), se pregunta aquí.
   *
   * @param owner ventana dueña
   * @param title título del diálogo
   * @param suggested ruta sugerida (carpeta y nombre); puede ser nula
   * @param description descripción del tipo de archivo
   * @param extension extensión sin punto, como {@code pdf}
   * @return la ruta elegida, con la extensión, o vacío si se canceló
   */
  static Optional<Path> chooseFile(
      Window owner, String title, Path suggested, String description, String extension) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(title);
    chooser
        .getExtensionFilters()
        .add(new FileChooser.ExtensionFilter(description, "*." + extension));
    if (suggested != null) {
      chooser.setInitialFileName(String.valueOf(suggested.getFileName()));
      folderOf(suggested).ifPresent(chooser::setInitialDirectory);
    }
    File file = chooser.showSaveDialog(owner);
    if (file == null) {
      return Optional.empty();
    }
    Path path = file.toPath();
    String name = String.valueOf(path.getFileName());
    if (name.toLowerCase(Locale.ROOT).endsWith("." + extension)) {
      return Optional.of(path);
    }
    // El diálogo del sistema confirmó el nombre sin la extensión; si con ella ya existe un
    // archivo, nadie confirmó reemplazarlo. Un enlace roto también cuenta como existente.
    Path withExtension = path.resolveSibling(name + "." + extension);
    if (Files.exists(withExtension, LinkOption.NOFOLLOW_LINKS)
        && !confirmReplace(owner, withExtension)) {
      return Optional.empty();
    }
    return Optional.of(withExtension);
  }

  private static boolean confirmReplace(Window owner, Path path) {
    ButtonType replace = new ButtonType(tr("Reemplazar"), ButtonBar.ButtonData.OK_DONE);
    ButtonType cancel = new ButtonType(tr("Cancelar"), ButtonBar.ButtonData.CANCEL_CLOSE);
    Alert alert =
        new Alert(
            Alert.AlertType.CONFIRMATION,
            tr("Ya existe «%s» en esa carpeta. ¿Quiere reemplazarlo?", path.getFileName()),
            replace,
            cancel);
    alert.initOwner(owner);
    alert.setTitle(tr("Reemplazar archivo"));
    alert.setHeaderText(null);
    // Mismos estilos y tema (claro u oscuro) que la ventana principal.
    if (owner != null && owner.getScene() != null) {
      alert.getDialogPane().getStylesheets().setAll(owner.getScene().getStylesheets());
      if (owner.getScene().getRoot() != null) {
        alert.getDialogPane().getStyleClass().addAll(owner.getScene().getRoot().getStyleClass());
      }
    }
    return alert.showAndWait().filter(replace::equals).isPresent();
  }

  /**
   * Pide una carpeta.
   *
   * @param owner ventana dueña
   * @param title título del diálogo
   * @param initial carpeta inicial; puede ser nula
   * @return la carpeta elegida, o vacío si se canceló
   */
  static Optional<Path> chooseFolder(Window owner, String title, Path initial) {
    DirectoryChooser chooser = new DirectoryChooser();
    chooser.setTitle(title);
    if (initial != null && initial.toFile().isDirectory()) {
      chooser.setInitialDirectory(initial.toFile());
    }
    return Optional.ofNullable(chooser.showDialog(owner)).map(File::toPath);
  }

  private static Optional<File> folderOf(Path path) {
    return Optional.ofNullable(path.toAbsolutePath().getParent())
        .map(Path::toFile)
        .filter(File::isDirectory);
  }
}
