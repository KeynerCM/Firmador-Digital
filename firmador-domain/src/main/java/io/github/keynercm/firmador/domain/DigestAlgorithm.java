package io.github.keynercm.firmador.domain;

/**
 * Algoritmos de resumen admitidos para firmar, según ETSI TS 119 312.
 *
 * <p>SHA-1 no se incluye a propósito: no es aceptable para firmas nuevas.
 */
public enum DigestAlgorithm {
  /** SHA-256, el algoritmo predeterminado. */
  SHA256("SHA-256"),
  /** SHA-384. */
  SHA384("SHA-384"),
  /** SHA-512. */
  SHA512("SHA-512");

  /** Algoritmo que usa el firmador cuando no se indica otro. */
  public static final DigestAlgorithm DEFAULT = SHA256;

  private final String javaName;

  DigestAlgorithm(String javaName) {
    this.javaName = javaName;
  }

  /**
   * Nombre estándar del algoritmo en la plataforma Java ({@code MessageDigest}).
   *
   * @return nombre como {@code "SHA-256"}
   */
  public String javaName() {
    return javaName;
  }
}
