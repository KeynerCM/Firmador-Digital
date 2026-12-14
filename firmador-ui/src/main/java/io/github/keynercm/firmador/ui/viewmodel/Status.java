package io.github.keynercm.firmador.ui.viewmodel;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import java.util.Objects;

/**
 * Mensaje de estado para el usuario.
 *
 * @param kind tipo de mensaje, que define su estilo
 * @param message texto para mostrar
 */
public record Status(Kind kind, String message) {

  /** Tipo de mensaje. */
  public enum Kind {
    /** Sin actividad. */
    IDLE,
    /** Información. */
    INFO,
    /** Trabajo en curso. */
    WORKING,
    /** Operación exitosa. */
    SUCCESS,
    /** Error. */
    ERROR
  }

  /** Valida los datos. */
  public Status {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(message, "message");
  }

  static Status idle() {
    return new Status(Kind.IDLE, tr("Abra un documento PDF para firmarlo."));
  }

  static Status info(String message) {
    return new Status(Kind.INFO, message);
  }

  static Status working(String message) {
    return new Status(Kind.WORKING, message);
  }

  static Status success(String message) {
    return new Status(Kind.SUCCESS, message);
  }

  static Status error(String message) {
    return new Status(Kind.ERROR, message);
  }

  /** Mensaje para el usuario: el de la excepción, sin trazas ni nombres de clase. */
  static String messageOf(Throwable error) {
    String message = error.getMessage();
    return message == null || message.isBlank() ? tr("Ocurrió un error inesperado.") : message;
  }
}
