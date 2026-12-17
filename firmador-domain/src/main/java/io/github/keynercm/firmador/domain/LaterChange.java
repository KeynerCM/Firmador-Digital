package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.translatable;
import static io.github.keynercm.firmador.domain.Texts.translate;

/** Tipo de cambio que se hizo al documento después de una firma. */
public enum LaterChange {
  /** Se agregaron otras firmas o sellos de tiempo de documento; es lo esperable al cofirmar. */
  OTHER_SIGNATURES(translatable("Se agregaron otras firmas después de esta firma."), false),
  /**
   * Se llenaron o cambiaron campos de formulario existentes. Es un cambio permitido; si además
   * cambió lo que se ve (<em>shadow replace</em>), se informa también {@link #VISUAL_DIFFERENCE}.
   */
  FORM_FILL(
      translatable("Se llenaron o cambiaron campos de formulario después de esta firma."), false),
  /**
   * Se agregaron, cambiaron o quitaron anotaciones. Es sospechoso porque la apariencia de cualquier
   * anotación puede tapar o imitar el contenido firmado (<em>evil annotation attack</em>), y la
   * comparación visual de DSS deja fuera las anotaciones nuevas.
   */
  ANNOTATIONS(
      translatable(
          "Se agregaron, cambiaron o quitaron anotaciones (comentarios, marcas o cuadros de texto)"
              + " después de esta firma. Una anotación puede tapar o imitar el contenido firmado."),
      true),
  /** Hay cambios que no encajan en ninguna categoría permitida. */
  UNDEFINED(
      translatable(
          "Hay cambios no clasificados después de esta firma: el contenido pudo haberse"
              + " alterado."),
      true),
  /**
   * Se llenaron campos después de firmar en un documento demasiado largo para comparar todas sus
   * páginas con la versión firmada: no se puede asegurar que lo que se ve sea lo firmado.
   */
  NOT_VISUALLY_COMPARED(
      translatable(
          "Se llenaron campos después de esta firma y el documento es demasiado largo para comparar"
              + " todas sus páginas con lo firmado: revise que se vea lo que se firmó."),
      true),
  /**
   * Se agregó un sello de tiempo de documento con apariencia visible: no tiene nada que mostrar,
   * así que puede estar tapando contenido firmado.
   */
  VISIBLE_DOCUMENT_TIMESTAMP(
      translatable(
          "Se agregó un sello de tiempo de documento visible, que no debería verse: puede estar"
              + " tapando contenido firmado."),
      true),
  /**
   * El documento tiene demasiados campos o anotaciones para revisar si alguno agregado después de
   * firmar tapa contenido firmado.
   */
  NOT_FULLY_INSPECTED(
      translatable(
          "El documento tiene demasiados campos o anotaciones para revisarlos todos: revise que se"
              + " vea lo que se firmó."),
      true),
  /** Alguna página se ve distinta de como estaba al firmar. */
  VISUAL_DIFFERENCE(translatable("Alguna página se ve distinta de como estaba al firmar."), true),
  /**
   * El archivo sigue después de su último fin ({@code %%EOF}) con datos que no forman una revisión
   * (<em>incremental saving attack</em> sin tabla de referencias). Este programa y DSS los ignoran,
   * pero un lector que reconstruye el archivo podría mostrarlos.
   */
  TRAILING_DATA(
      translatable(
          "El archivo tiene datos después de su final que no forman parte de ninguna revisión. Otros"
              + " lectores de PDF podrían mostrarlos en lugar de lo firmado."),
      true);

  private final String description;
  private final boolean suspicious;

  LaterChange(String description, boolean suspicious) {
    this.description = description;
    this.suspicious = suspicious;
  }

  /** {@return descripción para el usuario} */
  public String description() {
    return translate(description);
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
