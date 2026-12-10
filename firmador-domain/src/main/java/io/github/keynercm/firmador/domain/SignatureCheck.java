package io.github.keynercm.firmador.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Resultado de validar una firma.
 *
 * @param id identificador de la firma dentro del documento, estable entre validaciones
 * @param signerName nombre del firmante
 * @param indication resultado global
 * @param subIndication detalle del resultado, si no es válido
 * @param level nivel PAdES detectado, si corresponde a uno de los niveles Baseline
 * @param signingTime hora de la firma declarada por el firmante, si existe
 */
public record SignatureCheck(
    String id,
    String signerName,
    Indication indication,
    Optional<String> subIndication,
    Optional<SignatureLevel> level,
    Optional<Instant> signingTime) {

  /** Valida que no falten datos. */
  public SignatureCheck {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(signerName, "signerName");
    Objects.requireNonNull(indication, "indication");
    Objects.requireNonNull(subIndication, "subIndication");
    Objects.requireNonNull(level, "level");
    Objects.requireNonNull(signingTime, "signingTime");
  }

  /**
   * Indica si la firma es válida y alcanza el nivel mínimo de validez a largo plazo.
   *
   * @return {@code true} si es {@link Indication#TOTAL_PASSED} y su nivel es LTA
   */
  public boolean isValidLongTerm() {
    return indication == Indication.TOTAL_PASSED
        && level.map(SignatureLevel::isLongTermValid).orElse(false);
  }
}
