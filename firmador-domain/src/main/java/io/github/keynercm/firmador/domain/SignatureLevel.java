package io.github.keynercm.firmador.domain;

/**
 * Niveles de firma PAdES Baseline definidos en ETSI EN 319 142-1.
 *
 * <p>Cada nivel incluye al anterior. La política de formatos oficiales de Costa Rica exige firmas
 * con validez a largo plazo, por lo que el nivel mínimo aceptable para este firmador es {@link
 * #B_LTA}.
 */
public enum SignatureLevel {
  /** Firma básica: sin sello de tiempo ni datos de validación. */
  B_B,
  /** Firma con sello de tiempo de una TSA sobre el valor de la firma. */
  B_T,
  /** Firma con sello de tiempo y datos de validación (certificados, OCSP y CRL) incrustados. */
  B_LT,
  /** Firma con validación a largo plazo y sello de tiempo de documento sobre todo lo anterior. */
  B_LTA;

  /** Nivel mínimo que el firmador acepta producir. */
  public static final SignatureLevel MINIMUM_ACCEPTED = B_LTA;

  /**
   * Indica si este nivel incluye todas las garantías del nivel indicado.
   *
   * @param other nivel con el que se compara
   * @return {@code true} si este nivel es igual o superior a {@code other}
   */
  public boolean includes(SignatureLevel other) {
    return compareTo(other) >= 0;
  }

  /**
   * Indica si el nivel tiene sello de tiempo confiable (B-T o superior).
   *
   * @return {@code true} si la firma prueba cuándo se realizó
   */
  public boolean hasTrustedTime() {
    return includes(B_T);
  }

  /**
   * Indica si el nivel garantiza validez en el tiempo, que es lo que el validador GAUDI exige para
   * no mostrar la advertencia de validez a largo plazo.
   *
   * @return {@code true} si el nivel es igual o superior al mínimo aceptado
   */
  public boolean isLongTermValid() {
    return includes(MINIMUM_ACCEPTED);
  }
}
