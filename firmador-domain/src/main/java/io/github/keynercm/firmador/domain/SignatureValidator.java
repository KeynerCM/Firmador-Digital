package io.github.keynercm.firmador.domain;

/** Puerto que valida las firmas de un documento PDF. */
public interface SignatureValidator {

  /**
   * Valida todas las firmas y sellos de tiempo del documento.
   *
   * @param document documento a validar
   * @return resultado de cada firma; vacío si el documento no tiene firmas
   * @throws SigningException si el documento no se puede analizar
   */
  ValidationReport validate(PdfDocument document);
}
