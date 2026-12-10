package io.github.keynercm.firmador.adapter.dss;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.SignatureLevel;
import java.util.Optional;

/** Traducción entre los niveles e indicaciones de DSS y los del dominio. */
final class LevelMapping {

  private LevelMapping() {}

  static eu.europa.esig.dss.enumerations.SignatureLevel toDss(SignatureLevel level) {
    return switch (level) {
      case B_B -> eu.europa.esig.dss.enumerations.SignatureLevel.PAdES_BASELINE_B;
      case B_T -> eu.europa.esig.dss.enumerations.SignatureLevel.PAdES_BASELINE_T;
      case B_LT -> eu.europa.esig.dss.enumerations.SignatureLevel.PAdES_BASELINE_LT;
      case B_LTA -> eu.europa.esig.dss.enumerations.SignatureLevel.PAdES_BASELINE_LTA;
    };
  }

  static Optional<SignatureLevel> fromDss(eu.europa.esig.dss.enumerations.SignatureLevel level) {
    if (level == null) {
      return Optional.empty();
    }
    return switch (level) {
      case PAdES_BASELINE_B -> Optional.of(SignatureLevel.B_B);
      case PAdES_BASELINE_T -> Optional.of(SignatureLevel.B_T);
      case PAdES_BASELINE_LT -> Optional.of(SignatureLevel.B_LT);
      case PAdES_BASELINE_LTA -> Optional.of(SignatureLevel.B_LTA);
      default -> Optional.empty();
    };
  }

  static Indication fromDss(eu.europa.esig.dss.enumerations.Indication indication) {
    if (indication == null) {
      return Indication.INDETERMINATE;
    }
    return switch (indication) {
      case TOTAL_PASSED, PASSED -> Indication.TOTAL_PASSED;
      case TOTAL_FAILED, FAILED -> Indication.TOTAL_FAILED;
      default -> Indication.INDETERMINATE;
    };
  }
}
