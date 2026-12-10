package io.github.keynercm.firmador.application;

import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.Objects;

/** Valida las firmas de un documento. */
public final class ValidateDocumentUseCase {

  private final SignatureValidator validator;

  /**
   * Crea el caso de uso.
   *
   * @param validator puerto de validación
   */
  public ValidateDocumentUseCase(SignatureValidator validator) {
    this.validator = Objects.requireNonNull(validator, "validator");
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
}
