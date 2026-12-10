package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Fixtures.SIGNED;
import static io.github.keynercm.firmador.application.Fixtures.check;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidateDocumentUseCaseTest {

  @Test
  void delegatesToTheValidator() {
    ValidationReport expected =
        new ValidationReport(List.of(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));

    ValidationReport report = new ValidateDocumentUseCase(document -> expected).validate(SIGNED);

    assertThat(report).isEqualTo(expected);
  }
}
