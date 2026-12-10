package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SigningKeyTest {

  private static final Instant FROM = Instant.parse("2025-01-01T00:00:00Z");
  private static final Instant TO = Instant.parse("2029-01-01T00:00:00Z");
  private static final EncodedCertificate LEAF = EncodedCertificate.ofDer(new byte[] {1});
  private static final EncodedCertificate CA = EncodedCertificate.ofDer(new byte[] {2});

  private static SigningKey key(boolean nonRepudiation) {
    return new SigningKey("id", "PERSONA (FIRMA)", FROM, TO, nonRepudiation, List.of(LEAF, CA));
  }

  @Test
  void signingCertificateIsTheFirstOfTheChain() {
    assertThat(key(true).signingCertificate()).isEqualTo(LEAF);
  }

  @Test
  void isValidOnlyInsideTheValidityPeriod() {
    SigningKey key = key(true);

    assertThat(key.isValidAt(FROM)).isTrue();
    assertThat(key.isValidAt(TO)).isTrue();
    assertThat(key.isValidAt(FROM.minusSeconds(1))).isFalse();
    assertThat(key.isValidAt(TO.plusSeconds(1))).isFalse();
  }

  @Test
  void onlyNonRepudiationKeysInsideTheirValidityCanSign() {
    Instant now = Instant.parse("2026-12-10T00:00:00Z");

    assertThat(key(true).isUsableForSigningAt(now)).isTrue();
    assertThat(key(false).isUsableForSigningAt(now)).isFalse();
    assertThat(key(true).isUsableForSigningAt(TO.plusSeconds(1))).isFalse();
  }

  @Test
  void copiesTheCertificateChain() {
    List<EncodedCertificate> chain = new ArrayList<>(List.of(LEAF));
    SigningKey key = new SigningKey("id", "X", FROM, TO, true, chain);

    chain.add(CA);

    assertThat(key.certificateChain()).containsExactly(LEAF);
  }

  @Test
  void holderIdIsOptional() {
    assertThat(key(true).holderId()).isEmpty();
    SigningKey withId =
        new SigningKey(
            "id", "X", FROM, TO, true, List.of(LEAF), java.util.Optional.of("CPF-01-0001-0001"));
    assertThat(withId.holderId()).contains("CPF-01-0001-0001");
  }

  @Test
  void rejectsInvalidData() {
    assertThatThrownBy(() -> new SigningKey(" ", "X", FROM, TO, true, List.of(LEAF)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SigningKey("id", "X", TO, FROM, true, List.of(LEAF)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SigningKey("id", "X", FROM, TO, true, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
