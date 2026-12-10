package io.github.keynercm.firmador.domain;

/** Puerto que agrega una firma PAdES a un documento PDF. */
public interface PdfSigner {

  /**
   * Firma el documento con la llave de la solicitud.
   *
   * <p>Las firmas existentes se conservan (guardado incremental).
   *
   * @param request documento, llave, motivo y lugar
   * @param token dispositivo que guarda la llave
   * @param level nivel PAdES que debe tener la firma
   * @return documento firmado
   * @throws SigningException si no se puede producir la firma en el nivel pedido
   */
  PdfDocument sign(SignatureRequest request, SignatureToken token, SignatureLevel level);
}
