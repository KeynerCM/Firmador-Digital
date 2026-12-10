package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StampValuesTest {

  private static final ZonedDateTime TIME =
      ZonedDateTime.of(2026, 12, 10, 8, 5, 0, 0, ZoneId.of("America/Costa_Rica"));

  private static StampValues values() {
    return new StampValues(
        "Ana María Pérez",
        Optional.of("1-0234-0567"),
        TIME,
        Optional.of("Presidencia"),
        Optional.of("Aprobación"),
        Optional.empty());
  }

  @Test
  void replacesEveryKnownVariable() {
    assertThat(values().resolve("{nombre} · {cedula} · {cargo}"))
        .isEqualTo("Ana María Pérez · 1-0234-0567 · Presidencia");
    assertThat(values().resolve("Firmado el {fecha}")).isEqualTo("Firmado el 10/12/2026 08:05");
    assertThat(values().resolve("{motivo}")).isEqualTo("Aprobación");
  }

  @Test
  void missingValuesBecomeEmptyAndSpecialCharactersAreKept() {
    assertThat(values().resolve("Lugar: {lugar}")).isEqualTo("Lugar:");
    StampValues dollars =
        new StampValues(
            "A $1 \\ B",
            Optional.empty(),
            TIME,
            Optional.empty(),
            Optional.empty(),
            Optional.empty());
    assertThat(dollars.resolve("{nombre}")).isEqualTo("A $1 \\ B");
  }

  @Test
  void unknownVariablesAreRejected() {
    assertThatThrownBy(() -> values().resolve("{telefono}"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("{telefono}");
    assertThatThrownBy(() -> StampValues.requireKnownVariables("Hola {correo}"))
        .isInstanceOf(IllegalArgumentException.class);
    StampValues.requireKnownVariables("{nombre} {fecha}");
  }

  @Test
  void displayNameDropsTheCertificateSuffixAndCapitalises() {
    assertThat(StampValues.displayName("KEYNER ANDREY CERDAS MORALES (FIRMA)"))
        .isEqualTo("Keyner Andrey Cerdas Morales");
    assertThat(StampValues.displayName("MARÍA JOSÉ ZAMORA-VARGAS"))
        .isEqualTo("María José Zamora-Vargas");
  }

  @Test
  void displayIdFormatsCostaRicanSerialNumbers() {
    assertThat(StampValues.displayId("CPF-07-0317-0037")).isEqualTo("7-0317-0037");
    assertThat(StampValues.displayId("CPF-01-0234-0567")).isEqualTo("1-0234-0567");
    assertThat(StampValues.displayId("CPJ-3-101-123456")).isEqualTo("CPJ-3-101-123456");
  }
}
