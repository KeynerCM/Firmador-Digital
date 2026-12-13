package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.domain.StampTemplate;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Plantillas de sello: la incluida, las guardadas por el usuario y las de archivos. */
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

  /**
   * Plantillas guardadas por el usuario, ordenadas por nombre. Las que estén dañadas se omiten.
   *
   * @return las plantillas guardadas
   * @throws IOException si no se puede leer la carpeta de plantillas
   */
  List<StampTemplate> saved() throws IOException;

  /**
   * Guarda una plantilla; si ya hay una con el mismo nombre, la reemplaza.
   *
   * @param template plantilla
   * @throws IOException si no se puede escribir
   */
  void save(StampTemplate template) throws IOException;

  /**
   * Borra la plantilla guardada con ese nombre, si existe.
   *
   * @param name nombre de la plantilla
   * @throws IOException si no se puede borrar
   */
  void delete(String name) throws IOException;

  /**
   * Exporta una plantilla a un archivo elegido por el usuario, para compartirla.
   *
   * @param template plantilla
   * @param path archivo {@code .json} de destino
   * @throws IOException si no se puede escribir
   */
  void export(StampTemplate template, Path path) throws IOException;

  /**
   * Lee una imagen (PNG o JPEG) para agregarla a una plantilla.
   *
   * @param path archivo de imagen
   * @return contenido de la imagen
   * @throws IOException si no se puede leer o supera el tamaño máximo
   */
  byte[] readImage(Path path) throws IOException;
}
