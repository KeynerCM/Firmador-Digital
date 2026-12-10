package io.github.keynercm.firmador.domain;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resultado de validar las firmas de un documento.
 *
 * @param signatures resultado de cada firma, en el orden del documento
 */
public record ValidationReport(List<SignatureCheck> signatures) {

  /** Copia la lista de firmas. */
  public ValidationReport {
    Objects.requireNonNull(signatures, "signatures");
    signatures = List.copyOf(signatures);
  }

  /**
   * Identificadores de todas las firmas del documento.
   *
   * @return conjunto de identificadores
   */
  public Set<String> signatureIds() {
    return signatures.stream().map(SignatureCheck::id).collect(Collectors.toUnmodifiableSet());
  }

  /**
   * Firmas que no estaban en otro informe, por ejemplo las agregadas al firmar.
   *
   * @param previous informe del documento antes del cambio
   * @return firmas nuevas
   */
  public List<SignatureCheck> signaturesNotIn(ValidationReport previous) {
    Set<String> previousIds = previous.signatureIds();
    return signatures.stream().filter(check -> !previousIds.contains(check.id())).toList();
  }
}
