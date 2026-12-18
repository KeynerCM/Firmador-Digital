package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Elegir el certificado en la línea de comandos. */
class KeySelectionTest {

  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

  private static SigningKey key(String id) {
    return new SigningKey(
        id,
        "PERSONA (" + id + ")",
        NOW.minusSeconds(86_400),
        NOW.plusSeconds(86_400),
        true,
        List.of(EncodedCertificate.ofDer(new byte[] {1})));
  }

  @Test
  void withoutCertificatesItAsksToCheckTheCard() {
    assertThatThrownBy(() -> KeySelection.choose(List.of(), null))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("tarjeta");
  }

  @Test
  void aSingleCertificateIsUsedWithoutAskingForIt() {
    SigningKey only = key("a1b2");

    assertThat(KeySelection.choose(List.of(only), null)).isEqualTo(only);
  }

  @Test
  void severalCertificatesNeedTheIdOrTheStartOfIt() {
    SigningKey first = key("a1b2");
    SigningKey second = key("c3d4");
    List<SigningKey> keys = List.of(first, second);

    assertThatThrownBy(() -> KeySelection.choose(keys, null))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("--certificado");
    assertThat(KeySelection.choose(keys, "c3")).isEqualTo(second);
    assertThat(KeySelection.choose(keys, "a1b2")).isEqualTo(first);
  }

  @Test
  void anIdThatMatchesNoneOrSeveralIsRejected() {
    List<SigningKey> keys = List.of(key("a1b2"), key("a1c3"));

    assertThatThrownBy(() -> KeySelection.choose(keys, "zz"))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("coincide con 0");
    assertThatThrownBy(() -> KeySelection.choose(keys, "a1"))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("coincide con 2");
  }
}
