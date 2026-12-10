package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SignatureLevelTest {

  @Test
  void minimumAcceptedLevelIsLta() {
    assertThat(SignatureLevel.MINIMUM_ACCEPTED).isEqualTo(SignatureLevel.B_LTA);
  }

  @ParameterizedTest
  @EnumSource(SignatureLevel.class)
  void everyLevelIncludesItselfAndBasic(SignatureLevel level) {
    assertThat(level.includes(level)).isTrue();
    assertThat(level.includes(SignatureLevel.B_B)).isTrue();
  }

  @Test
  void lowerLevelsDoNotIncludeHigherOnes() {
    assertThat(SignatureLevel.B_T.includes(SignatureLevel.B_LT)).isFalse();
    assertThat(SignatureLevel.B_LT.includes(SignatureLevel.B_LTA)).isFalse();
  }

  @Test
  void basicSignatureHasNoTrustedTime() {
    assertThat(SignatureLevel.B_B.hasTrustedTime()).isFalse();
    assertThat(SignatureLevel.B_T.hasTrustedTime()).isTrue();
  }

  @ParameterizedTest
  @EnumSource(
      value = SignatureLevel.class,
      names = {"B_B", "B_T", "B_LT"})
  void onlyLtaIsLongTermValid(SignatureLevel level) {
    assertThat(level.isLongTermValid()).isFalse();
    assertThat(SignatureLevel.B_LTA.isLongTermValid()).isTrue();
  }
}
