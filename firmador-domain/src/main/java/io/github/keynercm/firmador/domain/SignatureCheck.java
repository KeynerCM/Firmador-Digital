package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.translatable;
import static io.github.keynercm.firmador.domain.Texts.translate;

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
 * @param details detalle de certificados, integridad, revocación, sellos y cambios, si el validador
 *     lo entrega
 */
public record SignatureCheck(
    String id,
    String signerName,
    Indication indication,
    Optional<String> subIndication,
    Optional<SignatureLevel> level,
    Optional<Instant> signingTime,
    Optional<SignatureDetails> details) {

  /** Valida que no falten datos. */
  public SignatureCheck {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(signerName, "signerName");
    Objects.requireNonNull(indication, "indication");
    Objects.requireNonNull(subIndication, "subIndication");
    Objects.requireNonNull(level, "level");
    Objects.requireNonNull(signingTime, "signingTime");
    Objects.requireNonNull(details, "details");
  }

  /**
   * Crea el resultado sin detalle.
   *
   * @param id identificador de la firma
   * @param signerName nombre del firmante
   * @param indication resultado global
   * @param subIndication detalle del resultado
   * @param level nivel PAdES detectado
   * @param signingTime hora declarada por el firmante
   */
  public SignatureCheck(
      String id,
      String signerName,
      Indication indication,
      Optional<String> subIndication,
      Optional<SignatureLevel> level,
      Optional<Instant> signingTime) {
    this(id, signerName, indication, subIndication, level, signingTime, Optional.empty());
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

  /**
   * Veredicto para el usuario, que combina el resultado y el nivel.
   *
   * @return el veredicto
   */
  public Verdict verdict() {
    return switch (indication) {
      case TOTAL_PASSED -> isValidLongTerm() ? Verdict.VALID_LONG_TERM : Verdict.VALID_SHORT_TERM;
      case INDETERMINATE -> Verdict.INDETERMINATE;
      case TOTAL_FAILED -> Verdict.INVALID;
    };
  }

  /** Veredicto de una firma, tal como lo resume GAUDI. */
  public enum Verdict {
    /** Válida y con validez a largo plazo (LTA). */
    VALID_LONG_TERM(translatable("Firma válida a largo plazo")),
    /** Válida hoy, pero sin garantía de validez en el tiempo (no es LTA). */
    VALID_SHORT_TERM(translatable("Firma válida, sin garantía de validez en el tiempo")),
    /** No se pudo determinar la validez. */
    INDETERMINATE(translatable("Validez indeterminada")),
    /** La firma no es válida. */
    INVALID(translatable("Firma inválida"));

    private final String description;

    Verdict(String description) {
      this.description = description;
    }

    /** {@return descripción para el usuario} */
    public String description() {
      return translate(description);
    }
  }
}
