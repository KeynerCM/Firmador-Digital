package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.translatable;
import static io.github.keynercm.firmador.domain.Texts.translate;

/**
 * Contenido de un PDF que puede ejecutarse o cambiar lo que se muestra según el lector.
 *
 * <p>Firmador no lo ejecuta, pero quien abra el documento firmado en otro lector sí podría. Por eso
 * se advierte antes de firmar (amenaza T9 de {@code docs/seguridad.md}).
 */
public enum ActiveContent {
  /** Código JavaScript del documento, de sus páginas, campos o anotaciones. */
  JAVASCRIPT(
      translatable("JavaScript"),
      translatable("código que otros lectores pueden ejecutar al abrir el documento")),
  /** Archivos adjuntos o incrustados. */
  EMBEDDED_FILES(
      translatable("Archivos adjuntos"),
      translatable("archivos dentro del PDF que la firma también cubre")),
  /** Acciones que abren programas o archivos externos. */
  LAUNCH_ACTIONS(
      translatable("Acciones de inicio"),
      translatable("acciones que intentan abrir programas o archivos")),
  /** Formularios XFA, que cada lector puede mostrar de forma distinta. */
  XFA_FORMS(
      translatable("Formulario XFA"),
      translatable("un formulario dinámico que puede verse distinto en otros lectores"));

  private final String title;
  private final String explanation;

  ActiveContent(String title, String explanation) {
    this.title = title;
    this.explanation = explanation;
  }

  /** {@return nombre corto para el usuario} */
  public String title() {
    return translate(title);
  }

  /** {@return qué es y por qué importa} */
  public String explanation() {
    return translate(explanation);
  }
}
