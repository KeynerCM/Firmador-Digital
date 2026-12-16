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
 */
public record BatchItemResult(String name, Optional<String> output, Optional<String> error) {

  /** Valida que el resultado sea un éxito o un fallo, no ambos. */
  public BatchItemResult {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(output, "output");
    Objects.requireNonNull(error, "error");
    if (output.isPresent() == error.isPresent()) {
      throw new IllegalArgumentException(tr("El resultado debe tener salida o error, no ambos"));
    }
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

  /** {@return si el documento se firmó} */
  public boolean isSigned() {
    return output.isPresent();
  }
}
