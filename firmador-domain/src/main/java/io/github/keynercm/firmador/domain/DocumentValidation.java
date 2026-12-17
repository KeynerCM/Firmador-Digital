package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.time.Instant;
import java.util.Objects;

/**
 * Validación completa de un documento, lista para mostrar o exportar como informe.
 *
 * @param documentName nombre del documento validado
 * @param sha256 resumen SHA-256 del documento, en hexadecimal, para identificarlo sin ambigüedad
 * @param size tamaño del documento en bytes
 * @param validatedAt momento de la validación
 * @param report resultado de cada firma
 */
public record DocumentValidation(
    String documentName, String sha256, long size, Instant validatedAt, ValidationReport report) {

  /** Valida que no falten datos. */
  public DocumentValidation {
    Objects.requireNonNull(documentName, "documentName");
    Objects.requireNonNull(sha256, "sha256");
    Objects.requireNonNull(validatedAt, "validatedAt");
    Objects.requireNonNull(report, "report");
    if (size < 0) {
      throw new IllegalArgumentException(tr("El tamaño no puede ser negativo"));
    }
  }

  /**
   * Crea la validación de un documento.
   *
   * @param document documento validado
   * @param validatedAt momento de la validación
   * @param report resultado
   * @return la validación
   */
  public static DocumentValidation of(
      PdfDocument document, Instant validatedAt, ValidationReport report) {
    return new DocumentValidation(
        document.name(), document.sha256(), document.size(), validatedAt, report);
  }

  /**
   * Indica si todas las firmas son válidas a largo plazo.
   *
   * @return {@code true} si hay al menos una firma y todas son válidas a largo plazo
   */
  public boolean allValidLongTerm() {
    return !report.signatures().isEmpty()
        && report.signatures().stream().allMatch(SignatureCheck::isValidLongTerm);
  }
}
