package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ValidationReportTest {

  private static SignatureCheck check(String id, Indication indication, SignatureLevel level) {
    return new SignatureCheck(
        id, "X", indication, Optional.empty(), Optional.ofNullable(level), Optional.empty());
  }

  @Test
  void findsSignaturesAddedSinceAPreviousReport() {
    ValidationReport before =
        new ValidationReport(List.of(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B)));
    ValidationReport after =
        new ValidationReport(
            List.of(
                check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B),
                check("b", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));

    assertThat(after.signaturesNotIn(before)).extracting(SignatureCheck::id).containsExactly("b");
    assertThat(after.signatureIds()).containsExactlyInAnyOrder("a", "b");
  }

  @Test
  void copiesTheList() {
    List<SignatureCheck> list = new ArrayList<>();
    ValidationReport report = new ValidationReport(list);

    list.add(check("a", Indication.TOTAL_PASSED, null));

    assertThat(report.signatures()).isEmpty();
  }

  @Test
  void longTermValidityNeedsTotalPassedAndLta() {
    assertThat(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA).isValidLongTerm())
        .isTrue();
    assertThat(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LT).isValidLongTerm())
        .isFalse();
    assertThat(check("a", Indication.INDETERMINATE, SignatureLevel.B_LTA).isValidLongTerm())
        .isFalse();
    assertThat(check("a", Indication.TOTAL_PASSED, null).isValidLongTerm()).isFalse();
  }
}
