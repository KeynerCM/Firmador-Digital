package io.github.keynercm.firmador.domain;

/** Resultado global de la validación de una firma, según ETSI EN 319 102-1. */
public enum Indication {
  /** La firma es válida. */
  TOTAL_PASSED,
  /** No se pudo determinar la validez, por ejemplo por falta de datos de revocación. */
  INDETERMINATE,
  /** La firma no es válida. */
  TOTAL_FAILED
}
