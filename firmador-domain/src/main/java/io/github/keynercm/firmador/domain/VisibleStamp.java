package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.util.Objects;
import java.util.Optional;

/**
 * Sello visible elegido para una firma: plantilla, ubicación y cargo a mostrar.
 *
 * @param template plantilla del sello
 * @param placement ubicación en el documento
 * @param position cargo, para la variable {@code {cargo}}
 */
public record VisibleStamp(
    StampTemplate template, StampPlacement placement, Optional<String> position) {

  /** Valida los datos. */
  public VisibleStamp {
    Objects.requireNonNull(template, "template");
    Objects.requireNonNull(placement, "placement");
    Objects.requireNonNull(position, "position");
    position.ifPresent(text -> {
      if (text.isBlank() || text.length() > 80) {
        throw new IllegalArgumentException(tr("El cargo debe tener entre 1 y 80 caracteres"));
      }
    });
  }
}
