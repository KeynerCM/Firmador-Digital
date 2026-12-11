package io.github.keynercm.firmador.domain;

/**
 * Puerto que amplía las firmas existentes de un PDF a un nivel superior agregando sellos de tiempo
 * y datos de validación, sin volver a firmar (no hace falta la tarjeta).
 */
public interface SignatureExtender {

  /**
   * Amplía todas las firmas del documento al nivel indicado.
   *
   * <p>El documento original se conserva dentro del resultado (guardado incremental), así que las
   * firmas existentes siguen cubriendo el mismo contenido.
   *
   * @param document documento firmado
   * @param level nivel al que se amplían las firmas
   * @return documento con las firmas ampliadas
   * @throws SigningException si no se pudo obtener el sello de tiempo o los datos de validación
   */
  PdfDocument extend(PdfDocument document, SignatureLevel level);
}
