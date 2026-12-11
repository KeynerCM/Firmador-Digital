package io.github.keynercm.firmador.domain;

/** Tipo de cambio que se hizo al documento después de una firma. */
public enum LaterChange {
  /** Se agregaron otras firmas o se llenaron campos de formulario; es lo esperable al cofirmar. */
  SIGNATURES_OR_FORM_FILL(
      "Se agregaron otras firmas o se llenaron campos de formulario después de esta firma.", false),
  /** Se agregaron, cambiaron o quitaron anotaciones. */
  ANNOTATIONS(
      "Se agregaron, cambiaron o quitaron anotaciones (comentarios o marcas) después de esta"
          + " firma.",
      false),
  /** Hay cambios que no encajan en ninguna categoría permitida. */
  UNDEFINED(
      "Hay cambios no clasificados después de esta firma: el contenido pudo haberse alterado.",
      true),
  /** Alguna página se ve distinta de como estaba al firmar. */
  VISUAL_DIFFERENCE("Alguna página se ve distinta de como estaba al firmar.", true);

  private final String description;
  private final boolean suspicious;

  LaterChange(String description, boolean suspicious) {
    this.description = description;
    this.suspicious = suspicious;
  }

  /** {@return descripción para el usuario} */
  public String description() {
    return description;
  }

  /**
   * Indica si el cambio puede alterar lo que el firmante vio.
   *
   * @return {@code true} si el cambio merece revisión
   */
  public boolean isSuspicious() {
    return suspicious;
  }
}
