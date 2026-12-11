package io.github.keynercm.firmador.domain;

import java.io.Serial;

/**
 * Error del dispositivo de firma: tarjeta retirada, lector desconectado, PIN incorrecto o
 * bloqueado.
 *
 * <p>Se distingue de otros errores de firma porque reintentar puede empeorar la situación: cada PIN
 * incorrecto descuenta un intento y la tarjeta se bloquea al agotarlos. Por eso un lote se detiene
 * ante este error en lugar de seguir con el siguiente documento.
 */
public class TokenException extends SigningException {

  @Serial private static final long serialVersionUID = 1L;

  /**
   * Crea la excepción.
   *
   * @param message explicación para el usuario
   * @param cause causa original
   */
  public TokenException(String message, Throwable cause) {
    super(message, cause);
  }
}
