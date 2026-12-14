package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.StampTemplate;
import javafx.beans.property.ObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;

/**
 * Menú «Plantilla: … ▾» de Firmar y Lote: la predeterminada, las guardadas por el usuario, una
 * desde archivo y un atajo al editor.
 */
final class TemplateMenu extends MenuButton {

  private final ObjectProperty<StampTemplate> current;
  private final StampTemplate defaultTemplate;
  private final ObservableList<StampTemplate> saved;
  private final Runnable fromFile;
  private final Runnable editTemplates;

  /**
   * Crea el menú.
   *
   * @param current plantilla elegida
   * @param defaultTemplate plantilla incluida en el programa
   * @param saved plantillas guardadas por el usuario, que mantiene el editor
   * @param fromFile abre una plantilla desde un archivo JSON
   * @param editTemplates lleva a la sección Plantillas
   */
  TemplateMenu(
      ObjectProperty<StampTemplate> current,
      StampTemplate defaultTemplate,
      ObservableList<StampTemplate> saved,
      Runnable fromFile,
      Runnable editTemplates) {
    this.current = current;
    this.defaultTemplate = defaultTemplate;
    this.saved = saved;
    this.fromFile = fromFile;
    this.editTemplates = editTemplates;
    getStyleClass().add("template-menu");
    setGraphic(Icons.icon(Icons.STAMP, 16, "icon-primary"));
    // La predeterminada se nombra en el idioma de la interfaz; su archivo la llama
    // «Predeterminado».
    textProperty()
        .bind(
            current.map(template ->
                tr(
                    "Plantilla: %s",
                    template.equals(defaultTemplate) ? tr("Predeterminada") : template.name())));
    setAccessibleText(tr("Elegir la plantilla del sello"));
    setMaxWidth(Double.MAX_VALUE);
    setOnShowing(event -> rebuild());
    rebuild();
    // Si se edita y guarda la plantilla en uso, se toma la versión nueva.
    saved.addListener(
        (ListChangeListener<StampTemplate>)
            change -> {
              StampTemplate chosen = current.get();
              if (chosen == null) {
                return;
              }
              saved.stream()
                  .filter(template -> template.name().equals(chosen.name()))
                  .filter(template -> !template.equals(chosen))
                  .findFirst()
                  .ifPresent(current::set);
            });
  }

  private void rebuild() {
    ToggleGroup group = new ToggleGroup();
    getItems().setAll(option(defaultTemplate, tr("Predeterminada"), group));
    if (saved.isEmpty()) {
      MenuItem none = new MenuItem(tr("Todavía no tiene plantillas guardadas"));
      none.setDisable(true);
      getItems().addAll(new SeparatorMenuItem(), none);
    } else {
      getItems().add(new SeparatorMenuItem());
      for (StampTemplate template : saved) {
        getItems().add(option(template, template.name(), group));
      }
    }
    MenuItem file = new MenuItem(tr("Desde un archivo…"));
    file.setOnAction(event -> fromFile.run());
    MenuItem edit = new MenuItem(tr("Crear o editar plantillas…"));
    edit.setOnAction(event -> editTemplates.run());
    getItems().addAll(new SeparatorMenuItem(), file, edit);
  }

  private RadioMenuItem option(StampTemplate template, String label, ToggleGroup group) {
    RadioMenuItem item = new RadioMenuItem(label);
    item.setToggleGroup(group);
    item.setSelected(template.equals(current.get()));
    item.setOnAction(event -> current.set(template));
    return item;
  }
}
