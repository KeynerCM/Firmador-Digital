package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.SignatureLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class LevelMappingTest {

  @ParameterizedTest
  @EnumSource(SignatureLevel.class)
  void levelsRoundTrip(SignatureLevel level) {
    assertThat(LevelMapping.fromDss(LevelMapping.toDss(level))).contains(level);
  }

  @Test
  void nonPadesBaselineLevelsAreUnknown() {
    assertThat(LevelMapping.fromDss(eu.europa.esig.dss.enumerations.SignatureLevel.PDF_NOT_ETSI))
        .isEmpty();
    assertThat(LevelMapping.fromDss((eu.europa.esig.dss.enumerations.SignatureLevel) null))
        .isEmpty();
  }

  @Test
  void indicationsCollapseToTheThreeEtsiOutcomes() {
    assertThat(LevelMapping.fromDss(eu.europa.esig.dss.enumerations.Indication.TOTAL_PASSED))
        .isEqualTo(Indication.TOTAL_PASSED);
    assertThat(LevelMapping.fromDss(eu.europa.esig.dss.enumerations.Indication.TOTAL_FAILED))
        .isEqualTo(Indication.TOTAL_FAILED);
    assertThat(LevelMapping.fromDss(eu.europa.esig.dss.enumerations.Indication.INDETERMINATE))
        .isEqualTo(Indication.INDETERMINATE);
    assertThat(LevelMapping.fromDss((eu.europa.esig.dss.enumerations.Indication) null))
        .isEqualTo(Indication.INDETERMINATE);
  }
}
