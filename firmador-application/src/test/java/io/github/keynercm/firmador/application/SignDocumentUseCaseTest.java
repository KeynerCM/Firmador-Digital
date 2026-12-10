package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Fixtures.CLOCK;
import static io.github.keynercm.firmador.application.Fixtures.NOW;
import static io.github.keynercm.firmador.application.Fixtures.SIGNED;
import static io.github.keynercm.firmador.application.Fixtures.UNSIGNED;
import static io.github.keynercm.firmador.application.Fixtures.check;
import static io.github.keynercm.firmador.application.Fixtures.key;
import static io.github.keynercm.firmador.application.Fixtures.signingKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfSigner;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SignDocumentUseCaseTest {

  private final Fixtures.FakeToken token = new Fixtures.FakeToken(List.of(signingKey()));

  /** Firmador que registra el nivel pedido y devuelve un documento fijo. */
  private static final class RecordingSigner implements PdfSigner {
    SignatureLevel requestedLevel;
    int calls;

    @Override
    public PdfDocument sign(
        SignatureRequest request,
        Optional<RenderedStamp> appearance,
        SignatureToken token,
        SignatureLevel level) {
      requestedLevel = level;
      calls++;
      return SIGNED;
    }
  }

  /** Validador que responde según el documento recibido. */
  private record MapValidator(Map<PdfDocument, ValidationReport> reports)
      implements SignatureValidator {
    @Override
    public ValidationReport validate(PdfDocument document) {
      return reports.get(document);
    }
  }

  private static SignatureValidator validatorWith(ValidationReport before, ValidationReport after) {
    return new MapValidator(Map.of(UNSIGNED, before, SIGNED, after));
  }

  private static ValidationReport report(io.github.keynercm.firmador.domain.SignatureCheck... c) {
    return new ValidationReport(List.of(c));
  }

  @Test
  void signsAtLtaAndReturnsTheVerifiedDocument() {
    RecordingSigner signer = new RecordingSigner();
    SignatureValidator validator =
        validatorWith(
            report(), report(check("new", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    SignDocumentUseCase useCase = new SignDocumentUseCase(signer, validator, CLOCK);

    PdfDocument result = useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token);

    assertThat(result).isEqualTo(SIGNED);
    assertThat(signer.requestedLevel).isEqualTo(SignatureLevel.B_LTA);
  }

  @Test
  void ignoresPreviousSignaturesOfOtherSigners() {
    SignatureValidator validator =
        validatorWith(
            report(check("old", Indication.INDETERMINATE, SignatureLevel.B_B)),
            report(
                check("old", Indication.INDETERMINATE, SignatureLevel.B_B),
                check("new", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    SignDocumentUseCase useCase = new SignDocumentUseCase(new RecordingSigner(), validator, CLOCK);

    assertThat(useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token)).isEqualTo(SIGNED);
  }

  @Test
  void rejectsResultBelowLta() {
    SignatureValidator validator =
        validatorWith(report(), report(check("new", Indication.TOTAL_PASSED, SignatureLevel.B_T)));
    SignDocumentUseCase useCase = new SignDocumentUseCase(new RecordingSigner(), validator, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("PAdES-BASELINE-LTA")
        .hasMessageContaining("B_T")
        .hasMessageContaining("no se guardó");
  }

  @Test
  void rejectsInvalidResultEvenAtLta() {
    SignatureValidator validator =
        validatorWith(
            report(), report(check("new", Indication.INDETERMINATE, SignatureLevel.B_LTA)));
    SignDocumentUseCase useCase = new SignDocumentUseCase(new RecordingSigner(), validator, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("INDETERMINATE / NO_POE");
  }

  @Test
  void rejectsWhenTheNewSignatureCannotBeIdentified() {
    SignatureValidator validator = validatorWith(report(), report());
    SignDocumentUseCase useCase = new SignDocumentUseCase(new RecordingSigner(), validator, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("0 firmas nuevas");
  }

  @Test
  void refusesAuthenticationCertificatesWithoutCallingTheSigner() {
    RecordingSigner signer = new RecordingSigner();
    SigningKey authentication = key("autenticacion", false, NOW.plusSeconds(60));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(signer, validatorWith(report(), report()), CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, authentication), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("autenticación");
    assertThat(signer.calls).isZero();
  }

  @Test
  void refusesExpiredCertificatesWithoutCallingTheSigner() {
    RecordingSigner signer = new RecordingSigner();
    SigningKey expired = key("vencida", true, NOW.minusSeconds(1));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(signer, validatorWith(report(), report()), CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, expired), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no está vigente");
    assertThat(signer.calls).isZero();
  }
}
