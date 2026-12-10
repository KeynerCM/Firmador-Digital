package io.github.keynercm.firmador.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Llave de firma disponible en un dispositivo (tarjeta o token), descrita por su certificado.
 *
 * <p>La llave privada nunca sale del dispositivo: este objeto solo identifica la llave y lleva la
 * cadena de certificados necesaria para construir la firma.
 *
 * @param id identificador estable de la llave dentro del dispositivo
 * @param subjectName nombre común del titular del certificado
 * @param notBefore inicio de la vigencia del certificado
 * @param notAfter fin de la vigencia del certificado
 * @param nonRepudiation si el certificado está habilitado para firma con no repudio; en las
 *     tarjetas de Costa Rica distingue el certificado de firma del de autenticación
 * @param certificateChain cadena de certificados, empezando por el de la llave
 */
public record SigningKey(
    String id,
    String subjectName,
    Instant notBefore,
    Instant notAfter,
    boolean nonRepudiation,
    List<EncodedCertificate> certificateChain) {

  /** Valida los datos y copia la cadena de certificados. */
  public SigningKey {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(subjectName, "subjectName");
    Objects.requireNonNull(notBefore, "notBefore");
    Objects.requireNonNull(notAfter, "notAfter");
    Objects.requireNonNull(certificateChain, "certificateChain");
    if (id.isBlank()) {
      throw new IllegalArgumentException("El identificador de la llave no puede estar vacío");
    }
    if (notAfter.isBefore(notBefore)) {
      throw new IllegalArgumentException("La vigencia del certificado termina antes de empezar");
    }
    certificateChain = List.copyOf(certificateChain);
    if (certificateChain.isEmpty()) {
      throw new IllegalArgumentException("La cadena de certificados no puede estar vacía");
    }
  }

  /**
   * Certificado de la llave (primer elemento de la cadena).
   *
   * @return el certificado del firmante
   */
  public EncodedCertificate signingCertificate() {
    return certificateChain.getFirst();
  }

  /**
   * Indica si el certificado está vigente en el instante dado.
   *
   * @param instant momento a evaluar
   * @return {@code true} si {@code notBefore <= instant <= notAfter}
   */
  public boolean isValidAt(Instant instant) {
    return !instant.isBefore(notBefore) && !instant.isAfter(notAfter);
  }

  /**
   * Indica si la llave sirve para firmar documentos en el instante dado: certificado vigente y
   * habilitado para no repudio.
   *
   * @param instant momento a evaluar
   * @return {@code true} si la llave es apta para firmar
   */
  public boolean isUsableForSigningAt(Instant instant) {
    return nonRepudiation && isValidAt(instant);
  }
}
