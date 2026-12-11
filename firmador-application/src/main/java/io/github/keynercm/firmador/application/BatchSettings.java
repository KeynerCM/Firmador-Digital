package io.github.keynercm.firmador.application;

import io.github.keynercm.firmador.domain.RelativeStampPosition;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampTemplate;
import java.util.Objects;
import java.util.Optional;

/**
 * Opciones comunes a todos los documentos de un lote.
 *
 * @param key llave con la que se firma
 * @param reason motivo, si se indica
 * @param location lugar, si se indica
 * @param template plantilla del sello; vacío para firmas invisibles
 * @param position posición del sello en cada documento
 * @param jobTitle cargo para la variable {@code {cargo}}
 */
public record BatchSettings(
    SigningKey key,
    Optional<String> reason,
    Optional<String> location,
    Optional<StampTemplate> template,
    RelativeStampPosition position,
    Optional<String> jobTitle) {

  /** Valida que no falten datos. */
  public BatchSettings {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(template, "template");
    Objects.requireNonNull(position, "position");
    Objects.requireNonNull(jobTitle, "jobTitle");
  }
}
