package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DigestAlgorithmTest {

  @ParameterizedTest
  @EnumSource(DigestAlgorithm.class)
  void javaNameIsSupportedByThePlatform(DigestAlgorithm algorithm) throws NoSuchAlgorithmException {
    assertThat(MessageDigest.getInstance(algorithm.javaName())).isNotNull();
  }

  @ParameterizedTest
  @EnumSource(DigestAlgorithm.class)
  void sha1IsNeverOffered(DigestAlgorithm algorithm) {
    assertThat(algorithm.javaName()).isNotEqualTo("SHA-1");
    assertThat(DigestAlgorithm.DEFAULT).isEqualTo(DigestAlgorithm.SHA256);
  }
}
