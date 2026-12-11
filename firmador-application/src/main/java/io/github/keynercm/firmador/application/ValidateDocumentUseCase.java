package io.github.keynercm.firmador.application;

import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.time.Clock;
import java.util.Objects;

/** Valida las firmas de un documento. */
public final class ValidateDocumentUseCase {

  private final SignatureValidator validator;
  private final Clock clock;

  /**
   * Crea el caso de uso.
   *
   * @param validator puerto de validación
   * @param clock reloj para fechar la validación
   */
  public ValidateDocumentUseCase(SignatureValidator validator, Clock clock) {
    this.validator = Objects.requireNonNull(validator, "validator");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * Valida el documento.
   *
   * @param document documento a validar
   * @return resultado de cada firma
   */
  public ValidationReport validate(PdfDocument document) {
    return validator.validate(Objects.requireNonNull(document, "document"));
  }

  /**
   * Valida el documento y lo identifica (nombre, SHA-256 y fecha) para mostrar o exportar el
   * informe (RF-08).
   *
   * @param document documento a validar
   * @return la validación completa
   */
  public DocumentValidation validateInDetail(PdfDocument document) {
    ValidationReport report = validate(document);
    return DocumentValidation.of(document, clock.instant(), report);
  }
}
