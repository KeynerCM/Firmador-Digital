package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import java.util.Objects;
import javafx.collections.ObservableList;

/**
 * Lo que necesitan Firmar y Lote para elegir la plantilla del sello.
 *
 * @param catalog plantillas: la predeterminada y la carga desde archivo
 * @param saved plantillas guardadas por el usuario, que mantiene el editor
 * @param edit lleva a la sección Plantillas
 */
record TemplateOptions(
    TemplateCatalog catalog, ObservableList<StampTemplate> saved, Runnable edit) {

  TemplateOptions {
    Objects.requireNonNull(catalog, "catalog");
    Objects.requireNonNull(saved, "saved");
    Objects.requireNonNull(edit, "edit");
  }
}
