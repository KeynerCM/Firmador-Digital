package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Texts.tr;

import java.util.Objects;
import java.util.Optional;

/**
 * Resultado de un documento del lote.
 *
 * @param name nombre del documento
 * @param output dónde quedó el documento firmado, si se firmó
 * @param error motivo del fallo, si no se firmó
 * @param cardProblem si no se firmó por un problema con la tarjeta, que detuvo el lote
 */
public record BatchItemResult(
    String name, Optional<String> output, Optional<String> error, boolean cardProblem) {

  /** Valida que el resultado sea un éxito o un fallo, no ambos. */
  public BatchItemResult {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(output, "output");
    Objects.requireNonNull(error, "error");
    if (output.isPresent() == error.isPresent()) {
      throw new IllegalArgumentException(tr("El resultado debe tener salida o error, no ambos"));
    }
    if (cardProblem && output.isPresent()) {
      throw new IllegalArgumentException(tr("El resultado debe tener salida o error, no ambos"));
    }
  }

  /**
   * Resultado sin problema de tarjeta.
   *
   * @param name nombre del documento
   * @param output dónde quedó el documento firmado, si se firmó
   * @param error motivo del fallo, si no se firmó
   */
  public BatchItemResult(String name, Optional<String> output, Optional<String> error) {
    this(name, output, error, false);
  }

  /**
   * Documento firmado.
   *
   * @param name nombre del documento
   * @param output dónde quedó
   * @return el resultado
   */
  public static BatchItemResult signed(String name, String output) {
    return new BatchItemResult(name, Optional.of(output), Optional.empty());
  }

  /**
   * Documento que no se pudo firmar.
   *
   * @param name nombre del documento
   * @param error motivo
   * @return el resultado
   */
  public static BatchItemResult failed(String name, String error) {
    return new BatchItemResult(name, Optional.empty(), Optional.of(error));
  }

  /**
   * Documento que no se firmó porque la tarjeta falló (PIN, lector o tarjeta retirada).
   *
   * @param name nombre del documento
   * @param error motivo
   * @return el resultado
   */
  public static BatchItemResult failedByCard(String name, String error) {
    return new BatchItemResult(name, Optional.empty(), Optional.of(error), true);
  }

  /** {@return si el documento se firmó} */
  public boolean isSigned() {
    return output.isPresent();
  }
}
