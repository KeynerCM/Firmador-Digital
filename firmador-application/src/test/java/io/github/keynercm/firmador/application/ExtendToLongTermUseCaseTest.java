package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Fixtures.SIGNED;
import static io.github.keynercm.firmador.application.Fixtures.UNSIGNED;
import static io.github.keynercm.firmador.application.Fixtures.check;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureExtender;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ExtendToLongTermUseCaseTest {

  /** Ampliador que registra el nivel pedido y devuelve {@link Fixtures#SIGNED}. */
  private static final class RecordingExtender implements SignatureExtender {
    SignatureLevel level;
    int calls;

    @Override
    public PdfDocument extend(PdfDocument document, SignatureLevel level) {
      this.level = level;
      calls++;
      return SIGNED;
    }
  }

  private static SignatureValidator validator(ValidationReport before, ValidationReport after) {
    Map<PdfDocument, ValidationReport> reports = Map.of(UNSIGNED, before, SIGNED, after);
    return reports::get;
  }

  private static ValidationReport report(SignatureCheck... checks) {
    return new ValidationReport(List.of(checks));
  }

  @Test
  void extendsToLtaAndChecksEverySignature() {
    RecordingExtender extender = new RecordingExtender();
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(
            extender,
            validator(
                report(
                    check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B),
                    check("b", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)),
                report(
                    check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA),
                    check("b", Indication.TOTAL_PASSED, SignatureLevel.B_LTA))));

    PdfDocument result = useCase.extend(UNSIGNED);

    assertThat(result).isEqualTo(SIGNED);
    assertThat(extender.level).isEqualTo(SignatureLevel.B_LTA);
  }

  @Test
  void refusesDocumentsWithoutSignatures() {
    RecordingExtender extender = new RecordingExtender();

    assertThatThrownBy(() ->
            new ExtendToLongTermUseCase(extender, validator(report(), report())).extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no tiene firmas");
    assertThat(extender.calls).isZero();
  }

  @Test
  void refusesInvalidSignatures() {
    RecordingExtender extender = new RecordingExtender();
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(
            extender,
            validator(report(check("a", Indication.TOTAL_FAILED, SignatureLevel.B_B)), report()));

    assertThatThrownBy(() -> useCase.extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no se puede ampliar una firma inválida");
    assertThat(extender.calls).isZero();
  }

  @Test
  void saysWhenThereIsNothingToExtend() {
    RecordingExtender extender = new RecordingExtender();
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(
            extender,
            validator(report(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)), report()));

    assertThatThrownBy(() -> useCase.extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("ya son válidas a largo plazo");
    assertThat(extender.calls).isZero();
  }

  @Test
  void discardsAResultThatIsNotLongTerm() {
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(
            new RecordingExtender(),
            validator(
                report(check("a", Indication.INDETERMINATE, SignatureLevel.B_B)),
                report(check("a", Indication.INDETERMINATE, SignatureLevel.B_LTA))));

    assertThatThrownBy(() -> useCase.extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no alcanzó el nivel PAdES-BASELINE-LTA")
        .hasMessageContaining("El documento no se guardó");
  }

  @Test
  void discardsAResultWithAnUnexpectedExtraSignature() {
    // SEC-M12: ampliar solo agrega sellos de tiempo, nunca firmas.
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(
            new RecordingExtender(),
            validator(
                report(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B)),
                report(
                    check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA),
                    check("intrusa", Indication.TOTAL_PASSED, SignatureLevel.B_LTA))));

    assertThatThrownBy(() -> useCase.extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no coinciden con las originales");
  }

  @Test
  void refusesToExtendADocumentWithSuspiciousChanges() {
    SignatureCheck tampered =
        withAnnotationsAdded(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B));
    RecordingExtender extender = new RecordingExtender();
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(extender, validator(report(tampered), report()));

    assertThatThrownBy(() -> useCase.extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("cambios sospechosos");
    assertThat(extender.calls).isZero();
  }

  @Test
  void discardsAResultWithSuspiciousChanges() {
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(
            new RecordingExtender(),
            validator(
                report(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B)),
                report(
                    withAnnotationsAdded(
                        check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)))));

    assertThatThrownBy(() -> useCase.extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("cambios sospechosos")
        .hasMessageContaining("no se guardó");
  }

  private static SignatureCheck withAnnotationsAdded(SignatureCheck base) {
    return new SignatureCheck(
        base.id(),
        base.signerName(),
        base.indication(),
        base.subIndication(),
        base.level(),
        base.signingTime(),
        Optional.of(
            new SignatureDetails(
                List.of(),
                true,
                true,
                true,
                RevocationInfo.unknown(),
                List.of(),
                Set.of(LaterChange.ANNOTATIONS),
                List.of(),
                List.of())));
  }

  @Test
  void discardsAResultThatLostASignature() {
    ExtendToLongTermUseCase useCase =
        new ExtendToLongTermUseCase(
            new RecordingExtender(),
            validator(
                report(
                    check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B),
                    check("b", Indication.TOTAL_PASSED, SignatureLevel.B_B)),
                report(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA))));

    assertThatThrownBy(() -> useCase.extend(UNSIGNED))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no coinciden con las originales");
  }

  @Test
  void canExtendOnlyValidOrIndeterminateDocumentsThatAreNotYetLongTerm() {
    assertThat(ExtendToLongTermUseCase.canExtend(report())).isFalse();
    assertThat(
            ExtendToLongTermUseCase.canExtend(
                report(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B))))
        .isTrue();
    assertThat(
            ExtendToLongTermUseCase.canExtend(
                report(check("a", Indication.INDETERMINATE, SignatureLevel.B_T))))
        .isTrue();
    assertThat(
            ExtendToLongTermUseCase.canExtend(
                report(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_LTA))))
        .isFalse();
    assertThat(
            ExtendToLongTermUseCase.canExtend(
                report(
                    check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B),
                    check("b", Indication.TOTAL_FAILED, SignatureLevel.B_B))))
        .isFalse();
    assertThat(
            ExtendToLongTermUseCase.canExtend(
                report(
                    withAnnotationsAdded(check("a", Indication.TOTAL_PASSED, SignatureLevel.B_B)))))
        .isFalse();
  }
}
