package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.domain.StampTemplate;
import java.io.IOException;
import java.nio.file.Path;

/** Plantillas de sello disponibles. */
public interface TemplateCatalog {

  /**
   * Plantilla incluida en la aplicación.
   *
   * @return la plantilla predeterminada
   */
  StampTemplate defaultTemplate();

  /**
   * Carga una plantilla desde un archivo.
   *
   * @param path archivo {@code .json}
   * @return la plantilla validada
   * @throws IOException si no se puede leer
   */
  StampTemplate load(Path path) throws IOException;
}
