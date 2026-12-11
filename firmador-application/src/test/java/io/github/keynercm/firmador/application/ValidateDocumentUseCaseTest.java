package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Fixtures.CLOCK;
import static io.github.keynercm.firmador.application.Fixtures.NOW;
import static io.github.keynercm.firmador.application.Fixtures.SIGNED;
import static io.github.keynercm.firmador.application.Fixtures.check;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.DocumentValidation;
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

    ValidationReport report =
        new ValidateDocumentUseCase(document -> expected, CLOCK).validate(SIGNED);

    assertThat(report).isEqualTo(expected);
  }

  @Test
  void detailedValidationIdentifiesTheDocumentAndTheMoment() {
    ValidationReport expected =
        new ValidationReport(List.of(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));

    DocumentValidation validation =
        new ValidateDocumentUseCase(document -> expected, CLOCK).validateInDetail(SIGNED);

    assertThat(validation.report()).isEqualTo(expected);
    assertThat(validation.documentName()).isEqualTo(SIGNED.name());
    assertThat(validation.sha256()).isEqualTo(SIGNED.sha256());
    assertThat(validation.size()).isEqualTo(SIGNED.size());
    assertThat(validation.validatedAt()).isEqualTo(NOW);
    assertThat(validation.allValidLongTerm()).isTrue();
  }
}
