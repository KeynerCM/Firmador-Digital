package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class EncodedCertificateTest {

  @Test
  void copiesTheInputArray() {
    byte[] input = {1, 2, 3};
    EncodedCertificate certificate = EncodedCertificate.ofDer(input);

    input[0] = 9;

    assertThat(certificate.der()).containsExactly(1, 2, 3);
  }

  @Test
  void returnsACopyThatCannotModifyTheCertificate() {
    EncodedCertificate certificate = EncodedCertificate.ofDer(new byte[] {1, 2, 3});

    certificate.der()[0] = 9;

    assertThat(certificate.der()).containsExactly(1, 2, 3);
  }

  @Test
  void rejectsEmptyInput() {
    assertThatThrownBy(() -> EncodedCertificate.ofDer(new byte[0]))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void comparesByContent() {
    EncodedCertificate first = EncodedCertificate.ofDer(new byte[] {1, 2});
    EncodedCertificate second = EncodedCertificate.ofDer(new byte[] {1, 2});

    assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    assertThat(first).isNotEqualTo(EncodedCertificate.ofDer(new byte[] {3}));
    assertThat(first.toString()).isEqualTo("EncodedCertificate[2 bytes]");
  }
}
