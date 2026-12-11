package io.github.keynercm.firmador.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Sello de tiempo que protege una firma.
 *
 * @param kind tipo de sello
 * @param productionTime hora certificada por la autoridad de sellado de tiempo
 * @param producer nombre de la autoridad de sellado de tiempo
 * @param valid si el sello es criptográficamente correcto y su cadena es confiable
 */
public record TimestampInfo(Kind kind, Instant productionTime, String producer, boolean valid) {

  /** Tipo de sello de tiempo. */
  public enum Kind {
    /** Sello sobre el valor de la firma (nivel B-T). */
    SIGNATURE("Sello de tiempo de la firma"),
    /** Sello de tiempo de documento, que protege también los datos de validación (nivel LTA). */
    DOCUMENT("Sello de tiempo de documento"),
    /** Sello sobre el contenido, previo a la firma. */
    CONTENT("Sello de tiempo del contenido"),
    /** Otro tipo de sello. */
    OTHER("Sello de tiempo");

    private final String description;

    Kind(String description) {
      this.description = description;
    }

    /** {@return descripción para el usuario} */
    public String description() {
      return description;
    }
  }

  /** Valida que no falten datos. */
  public TimestampInfo {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(productionTime, "productionTime");
    Objects.requireNonNull(producer, "producer");
  }
}
