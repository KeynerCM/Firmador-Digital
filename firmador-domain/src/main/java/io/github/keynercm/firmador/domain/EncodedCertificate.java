package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.util.Arrays;
import java.util.Objects;

/**
 * Certificado X.509 codificado en DER.
 *
 * <p>El dominio no interpreta el certificado; solo lo transporta entre adaptadores. La clase es
 * inmutable: copia el arreglo al recibirlo y al entregarlo.
 */
public final class EncodedCertificate {

  private final byte[] der;

  private EncodedCertificate(byte[] der) {
    this.der = der;
  }

  /**
   * Crea un certificado a partir de su codificación DER.
   *
   * @param der bytes del certificado; se copian
   * @return el certificado
   * @throws IllegalArgumentException si el arreglo está vacío
   */
  public static EncodedCertificate ofDer(byte[] der) {
    Objects.requireNonNull(der, "der");
    if (der.length == 0) {
      throw new IllegalArgumentException(tr("El certificado no puede estar vacío"));
    }
    return new EncodedCertificate(der.clone());
  }

  /**
   * Devuelve una copia de la codificación DER.
   *
   * @return bytes del certificado
   */
  public byte[] der() {
    return der.clone();
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof EncodedCertificate that && Arrays.equals(der, that.der);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(der);
  }

  @Override
  public String toString() {
    return "EncodedCertificate[" + der.length + " bytes]";
  }
}
