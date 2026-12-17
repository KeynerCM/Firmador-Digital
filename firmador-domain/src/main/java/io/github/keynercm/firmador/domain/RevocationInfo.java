package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.translatable;
import static io.github.keynercm.firmador.domain.Texts.translate;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Estado de revocación del certificado del firmante según la fuente más reciente (OCSP o CRL).
 *
 * @param status estado
 * @param source fuente consultada, por ejemplo {@code OCSP} o {@code CRL}
 * @param producedAt fecha de la respuesta OCSP o de la CRL
 * @param revokedAt fecha de revocación, si el certificado está revocado
 */
public record RevocationInfo(
    Status status,
    Optional<String> source,
    Optional<Instant> producedAt,
    Optional<Instant> revokedAt) {

  /** Estado de revocación de un certificado. */
  public enum Status {
    /** El certificado no está revocado. */
    GOOD(translatable("Vigente, no revocado")),
    /** El certificado está revocado. */
    REVOKED(translatable("Revocado")),
    /** No hay datos de revocación que permitan saberlo. */
    UNKNOWN(translatable("Sin datos de revocación"));

    private final String description;

    Status(String description) {
      this.description = description;
    }

    /** {@return descripción para el usuario} */
    public String description() {
      return translate(description);
    }
  }

  /** Valida que no falten datos. */
  public RevocationInfo {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(producedAt, "producedAt");
    Objects.requireNonNull(revokedAt, "revokedAt");
  }

  /**
   * Estado sin datos de revocación.
   *
   * @return estado {@link Status#UNKNOWN}
   */
  public static RevocationInfo unknown() {
    return new RevocationInfo(Status.UNKNOWN, Optional.empty(), Optional.empty(), Optional.empty());
  }
}
