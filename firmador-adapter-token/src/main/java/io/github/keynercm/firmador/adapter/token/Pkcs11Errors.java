package io.github.keynercm.firmador.adapter.token;

import static io.github.keynercm.firmador.adapter.token.Texts.tr;

import io.github.keynercm.firmador.domain.TokenException;
import java.util.Optional;

/**
 * Explica los errores de PKCS#11 que el usuario puede resolver.
 *
 * <p>SunPKCS11 los entrega dentro de la cadena de causas con el nombre del código ({@code
 * CKR_PIN_INCORRECT}). Distinguir un PIN incorrecto o una tarjeta bloqueada importa: la tarjeta se
 * bloquea tras pocos intentos fallidos, y un mensaje genérico invita a probar de nuevo a ciegas.
 */
final class Pkcs11Errors {

  private Pkcs11Errors() {}

  /**
   * Busca un código conocido en la cadena de causas.
   *
   * @param error error de la tarjeta
   * @return el mensaje para el usuario, o vacío si no hay un código conocido
   */
  static Optional<String> describe(Throwable error) {
    // Un error propio dentro de la cadena (por ejemplo, la persona canceló el PIN) ya trae su
    // mensaje para el usuario.
    for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
      if (cause instanceof TokenException token) {
        return Optional.ofNullable(token.getMessage());
      }
    }
    for (Throwable cause = error; cause != null; cause = cause.getCause()) {
      String message = String.valueOf(cause.getMessage());
      if (message.contains("CKR_PIN_LOCKED")) {
        return Optional.of(
            tr(
                "La tarjeta está bloqueada por intentos fallidos de PIN. Para desbloquearla, acuda a"
                    + " la oficina donde la obtuvo."));
      }
      if (message.contains("CKR_PIN_INCORRECT")) {
        return Optional.of(
            tr(
                "El PIN es incorrecto. Revíselo antes de intentar otra vez: tras varios intentos"
                    + " fallidos la tarjeta se bloquea."));
      }
      if (message.contains("CKR_PIN_LEN_RANGE") || message.contains("CKR_PIN_INVALID")) {
        return Optional.of(tr("El PIN no tiene un formato válido para esta tarjeta."));
      }
      if (message.contains("CKR_PIN_EXPIRED")) {
        return Optional.of(tr("El PIN de la tarjeta venció; hay que cambiarlo antes de firmar."));
      }
      if (message.contains("CKR_TOKEN_NOT_PRESENT")
          || message.contains("CKR_DEVICE_REMOVED")
          || message.contains("CKR_TOKEN_NOT_RECOGNIZED")) {
        return Optional.of(
            tr("No hay una tarjeta en el lector, o se retiró. Insértela y vuelva a leerla."));
      }
      if (message.contains("CKR_SLOT_ID_INVALID")) {
        return Optional.of(
            tr(
                "El lector indicado no existe. Revise el número de lector (--slot) o quite la opción"
                    + " para usar el primero."));
      }
      if (message.contains("CKR_USER_PIN_NOT_INITIALIZED")) {
        return Optional.of(
            tr(
                "La tarjeta todavía no tiene un PIN asignado. Acuda a la oficina donde la obtuvo"
                    + " para activarla."));
      }
    }
    return Optional.empty();
  }
}
