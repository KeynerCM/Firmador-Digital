package io.github.keynercm.firmador.ui.view;

import java.io.File;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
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
    FileChooser chooser = new FileChooser();
    chooser.setTitle(title);
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Documentos PDF", "*.pdf"));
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
    return Optional.of(
        name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? path : path.resolveSibling(name + ".pdf"));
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
