package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.Status;
import java.io.File;
import java.util.function.Consumer;
import javafx.beans.property.ObjectProperty;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** Elección de una plantilla de sello desde un archivo JSON, común a la firma y al lote. */
final class TemplateChooser {

  private TemplateChooser() {}

  static void choose(
      Window owner,
      TemplateCatalog templates,
      UiExecutor executor,
      Consumer<StampTemplate> onLoaded,
      ObjectProperty<Status> status) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(tr("Elegir plantilla de sello"));
    chooser
        .getExtensionFilters()
        .add(new FileChooser.ExtensionFilter(tr("Plantillas de sello"), "*.json"));
    File file = chooser.showOpenDialog(owner);
    if (file == null) {
      return;
    }
    executor.run(
        () -> templates.load(file.toPath()),
        onLoaded,
        error ->
            status.set(
                new Status(
                    Status.Kind.ERROR,
                    tr("No se pudo cargar la plantilla: %s", error.getMessage()))));
  }
}
