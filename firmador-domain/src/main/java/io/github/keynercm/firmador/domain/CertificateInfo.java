package io.github.keynercm.firmador.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Datos de un certificado de la cadena de una firma, para mostrarlos en el informe.
 *
 * @param commonName nombre común (CN) del titular
 * @param holderId número de identificación del titular (serialNumber del sujeto), si lo tiene
 * @param issuerName nombre común de quien emitió el certificado
 * @param serialNumber número de serie del certificado
 * @param notBefore inicio de la vigencia
 * @param notAfter fin de la vigencia
 */
public record CertificateInfo(
    String commonName,
    Optional<String> holderId,
    String issuerName,
    String serialNumber,
    Instant notBefore,
    Instant notAfter) {

  /** Valida que no falten datos. */
  public CertificateInfo {
    Objects.requireNonNull(commonName, "commonName");
    Objects.requireNonNull(holderId, "holderId");
    Objects.requireNonNull(issuerName, "issuerName");
    Objects.requireNonNull(serialNumber, "serialNumber");
    Objects.requireNonNull(notBefore, "notBefore");
    Objects.requireNonNull(notAfter, "notAfter");
  }

  /**
   * Indica si el certificado estaba vigente en un momento dado.
   *
   * @param instant momento a evaluar
   * @return {@code true} si el momento está dentro de la vigencia
   */
  public boolean isValidAt(Instant instant) {
    return !instant.isBefore(notBefore) && !instant.isAfter(notAfter);
  }
}
