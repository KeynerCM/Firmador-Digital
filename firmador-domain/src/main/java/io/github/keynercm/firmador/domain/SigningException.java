package io.github.keynercm.firmador.domain;

import java.io.Serial;

/**
 * Error al firmar o validar un documento, con un mensaje apto para mostrar al usuario.
 *
 * <p>Los adaptadores traducen las excepciones de sus librerías a esta excepción para que ni la UI
 * ni los casos de uso dependan de ellas.
 */
public class SigningException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  /**
   * Crea la excepción con un mensaje.
   *
   * @param message explicación para el usuario
   */
  public SigningException(String message) {
    super(message);
  }

  /**
   * Crea la excepción con un mensaje y su causa técnica.
   *
   * @param message explicación para el usuario
   * @param cause causa original
   */
  public SigningException(String message, Throwable cause) {
    super(message, cause);
  }
}
