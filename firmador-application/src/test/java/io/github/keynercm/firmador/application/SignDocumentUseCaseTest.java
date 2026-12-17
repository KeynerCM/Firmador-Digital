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
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampRenderer;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SignDocumentUseCaseTest {

  private final Fixtures.FakeToken token = new Fixtures.FakeToken(List.of(signingKey()));

  /** Dibujante que no debe usarse en las pruebas de firma invisible. */
  private static final StampRenderer NO_STAMPS =
      (stamp, values) -> {
        throw new AssertionError("No se esperaba un sello visible");
      };

  /** Firmador que registra el nivel pedido y devuelve un documento fijo. */
  private static final class RecordingSigner implements PdfSigner {
    SignatureLevel requestedLevel;
    Optional<RenderedStamp> appearance;
    int calls;

    @Override
    public PdfDocument sign(
        SignatureRequest request,
        Optional<RenderedStamp> appearance,
        SignatureToken token,
        SignatureLevel level) {
      requestedLevel = level;
      this.appearance = appearance;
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
    SignDocumentUseCase useCase = new SignDocumentUseCase(signer, validator, NO_STAMPS, CLOCK);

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
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

    assertThat(useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token)).isEqualTo(SIGNED);
  }

  @Test
  void refusesASignatureThatInvalidatesAPreviousOne() {
    // SEC-A10: por ejemplo, un documento certificado que no admite más firmas.
    SignatureValidator validator =
        validatorWith(
            report(check("old", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)),
            report(
                check("old", Indication.TOTAL_FAILED, SignatureLevel.B_LTA),
                check("new", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("alteraría la firma");
  }

  @Test
  void refusesASignatureAfterWhichAPreviousOneCanNoLongerBeChecked() {
    SignatureValidator validator =
        validatorWith(
            report(check("old", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)),
            report(
                check("old", Indication.INDETERMINATE, SignatureLevel.B_LTA),
                check("new", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("ya no se pudo comprobar")
        .hasMessageContaining("no se guardó");
  }

  @Test
  void refusesASignatureThatTurnsAnUncheckedPreviousOneInvalid() {
    SignatureValidator validator =
        validatorWith(
            report(check("old", Indication.INDETERMINATE, SignatureLevel.B_LTA)),
            report(
                check("old", Indication.TOTAL_FAILED, SignatureLevel.B_LTA),
                check("new", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("alteraría la firma");
  }

  @Test
  void refusesASignatureThatMakesAPreviousOneDisappear() {
    SignatureValidator validator =
        validatorWith(
            report(check("old", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)),
            report(check("new", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("desaparecer");
  }

  @Test
  void rejectsResultBelowLta() {
    SignatureValidator validator =
        validatorWith(report(), report(check("new", Indication.TOTAL_PASSED, SignatureLevel.B_T)));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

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
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("INDETERMINATE / NO_POE");
  }

  @Test
  void rejectsWhenTheNewSignatureCannotBeIdentified() {
    SignatureValidator validator = validatorWith(report(), report());
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(new RecordingSigner(), validator, NO_STAMPS, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, signingKey()), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("0 firmas nuevas");
  }

  @Test
  void rendersTheVisibleStampWithCertificateDataAndPassesItToTheSigner() {
    RecordingSigner signer = new RecordingSigner();
    List<StampValues> captured = new java.util.ArrayList<>();
    RenderedStamp rendered =
        new RenderedStamp(new byte[] {(byte) 0x89, 'P', 'N', 'G'}, PLACEMENT, 60);
    StampRenderer renderer =
        (stamp, values) -> {
          captured.add(values);
          return rendered;
        };
    SigningKey key =
        new SigningKey(
            "firma",
            "ANA MARÍA PÉREZ (FIRMA)",
            NOW.minusSeconds(60),
            NOW.plusSeconds(60),
            true,
            signingKey().certificateChain(),
            Optional.of("CPF-01-0234-0567"));
    SignatureValidator validator =
        validatorWith(
            report(), report(check("new", Indication.TOTAL_PASSED, SignatureLevel.B_LTA)));
    SignatureRequest request =
        new SignatureRequest(
            UNSIGNED,
            key,
            Optional.of("Aprobación"),
            Optional.of("Limón"),
            Optional.of(
                new VisibleStamp(
                    template("{nombre} {cedula}"), PLACEMENT, Optional.of("Presidencia"))));

    new SignDocumentUseCase(signer, validator, renderer, CLOCK).sign(request, token);

    assertThat(signer.appearance).contains(rendered);
    StampValues values = captured.getFirst();
    assertThat(values.holderName()).isEqualTo("Ana María Pérez");
    assertThat(values.holderId()).contains("1-0234-0567");
    assertThat(values.position()).contains("Presidencia");
    assertThat(values.reason()).contains("Aprobación");
    assertThat(values.signingTime().toInstant()).isEqualTo(NOW);
  }

  @Test
  void rejectsUnknownStampVariablesBeforeSigning() {
    RecordingSigner signer = new RecordingSigner();
    SignatureRequest request =
        new SignatureRequest(
            UNSIGNED,
            signingKey(),
            Optional.empty(),
            Optional.empty(),
            Optional.of(new VisibleStamp(template("{telefono}"), PLACEMENT, Optional.empty())));

    assertThatThrownBy(() ->
            new SignDocumentUseCase(signer, validatorWith(report(), report()), NO_STAMPS, CLOCK)
                .sign(request, token))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("{telefono}");
    assertThat(signer.calls).isZero();
  }

  private static final StampPlacement PLACEMENT = new StampPlacement(1, 300, 600, 180);

  private static StampTemplate template(String text) {
    return new StampTemplate(
        "Prueba",
        180,
        60,
        List.of(new StampElement.Text(new StampBox(0, 0, 180, 20), text, 10, false, "#000000")));
  }

  @Test
  void refusesAuthenticationCertificatesWithoutCallingTheSigner() {
    RecordingSigner signer = new RecordingSigner();
    SigningKey authentication = key("autenticacion", false, NOW.plusSeconds(60));
    SignDocumentUseCase useCase =
        new SignDocumentUseCase(signer, validatorWith(report(), report()), NO_STAMPS, CLOCK);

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
        new SignDocumentUseCase(signer, validatorWith(report(), report()), NO_STAMPS, CLOCK);

    assertThatThrownBy(() -> useCase.sign(SignatureRequest.of(UNSIGNED, expired), token))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no está vigente");
    assertThat(signer.calls).isZero();
  }
}
