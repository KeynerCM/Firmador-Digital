package io.github.keynercm.firmador.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Detalle de la validación de una firma: certificados, integridad, revocación, sellos de tiempo y
 * cambios posteriores. Es lo que muestra el informe de validación (RF-08).
 *
 * @param certificateChain cadena del firmante, empezando por su certificado
 * @param chainTrusted si la cadena llega a una raíz de confianza
 * @param signatureIntact si el valor de la firma corresponde a la llave del certificado
 * @param signedDataIntact si el contenido firmado no cambió (el resumen coincide)
 * @param revocation estado de revocación del certificado del firmante
 * @param timestamps sellos de tiempo que protegen la firma, en orden cronológico
 * @param laterChanges cambios hechos al documento después de la firma
 * @param errors errores que reportó el motor de validación
 * @param warnings advertencias que reportó el motor de validación
 */
public record SignatureDetails(
    List<CertificateInfo> certificateChain,
    boolean chainTrusted,
    boolean signatureIntact,
    boolean signedDataIntact,
    RevocationInfo revocation,
    List<TimestampInfo> timestamps,
    Set<LaterChange> laterChanges,
    List<String> errors,
    List<String> warnings) {

  /** Copia las colecciones y ordena los sellos de tiempo. */
  public SignatureDetails {
    Objects.requireNonNull(revocation, "revocation");
    certificateChain = List.copyOf(certificateChain);
    timestamps =
        List.copyOf(
            timestamps.stream()
                .sorted(Comparator.comparing(TimestampInfo::productionTime))
                .toList());
    EnumSet<LaterChange> changes = EnumSet.noneOf(LaterChange.class);
    changes.addAll(laterChanges);
    laterChanges = Collections.unmodifiableSet(changes);
    errors = List.copyOf(errors);
    warnings = List.copyOf(warnings);
  }

  /**
   * Certificado del firmante.
   *
   * @return el primer certificado de la cadena, si se identificó
   */
  public Optional<CertificateInfo> signer() {
    return certificateChain.isEmpty() ? Optional.empty() : Optional.of(certificateChain.getFirst());
  }

  /**
   * Hora certificada de la firma: la del primer sello de tiempo válido que la protege. A diferencia
   * de la hora declarada por el firmante, esta la prueba una autoridad de sellado.
   *
   * @return hora certificada, si la firma tiene algún sello de tiempo válido
   */
  public Optional<Instant> certifiedTime() {
    return timestamps.stream()
        .filter(TimestampInfo::valid)
        .map(TimestampInfo::productionTime)
        .min(Comparator.naturalOrder());
  }

  /**
   * Indica si hay cambios posteriores que pueden alterar lo que el firmante vio.
   *
   * @return {@code true} si algún cambio posterior es sospechoso
   */
  public boolean hasSuspiciousChanges() {
    return laterChanges.stream().anyMatch(LaterChange::isSuspicious);
  }
}
