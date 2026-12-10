package io.github.keynercm.firmador.domain;

/** Puerto que dibuja una plantilla de sello con sus valores. */
public interface StampRenderer {

  /**
   * Dibuja el sello.
   *
   * @param stamp plantilla y ubicación
   * @param values valores de las variables de texto
   * @return el sello dibujado
   */
  RenderedStamp render(VisibleStamp stamp, StampValues values);
}
