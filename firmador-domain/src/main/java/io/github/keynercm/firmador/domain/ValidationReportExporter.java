package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.translatable;
import static io.github.keynercm.firmador.domain.Texts.translate;

/** Puerto que convierte una validación en un informe para guardar o compartir. */
public interface ValidationReportExporter {

  /**
   * Formato del informe.
   *
   * @return el formato
   */
  ReportFormat format();

  /**
   * Genera el informe.
   *
   * @param validation validación del documento
   * @return contenido del informe
   */
  byte[] export(DocumentValidation validation);

  /** Formatos de informe disponibles. */
  enum ReportFormat {
    /** Informe legible en PDF. */
    PDF("pdf", translatable("Informe PDF")),
    /** Datos estructurados en JSON, para otros sistemas. */
    JSON("json", translatable("Datos JSON"));

    private final String extension;
    private final String description;

    ReportFormat(String extension, String description) {
      this.extension = extension;
      this.description = description;
    }

    /** {@return extensión del archivo, sin punto} */
    public String extension() {
      return extension;
    }

    /** {@return descripción para el usuario} */
    public String description() {
      return translate(description);
    }
  }
}
