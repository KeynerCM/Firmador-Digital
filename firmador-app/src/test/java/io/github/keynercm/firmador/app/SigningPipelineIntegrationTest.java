package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.dss.DssPadesSigner;
import io.github.keynercm.firmador.adapter.dss.DssSignatureValidator;
import io.github.keynercm.firmador.adapter.dss.DssTrustServices;
import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.adapter.pdfbox.Java2dStampRenderer;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SigningException;
import java.time.Clock;
import org.junit.jupiter.api.Test;

/**
 * Integra el caso de uso de firma con los adaptadores reales de DSS y la PKI de prueba: es el mismo
 * cableado que usa la CLI, salvo la tarjeta y los servicios en línea.
 */
class SigningPipelineIntegrationTest {

  private static final PdfDocument unsigned = TestDocuments.blankPdf("constancia.pdf");

  private static SignDocumentUseCase useCase(DssTrustServices services) {
    return new SignDocumentUseCase(
        new DssPadesSigner(services),
        new DssSignatureValidator(services),
        new Java2dStampRenderer(),
        Clock.systemUTC());
  }

  @Test
  void signsVerifiesAndCanBeSignedAgainBySomeoneElse() {
    TestPki pki = TestPki.create();
    TestPki secondSigner = TestPki.create();

    PdfDocument once =
        useCase(pki.trustServices())
            .sign(SignatureRequest.of(unsigned, pki.signingKey()), pki.token());

    assertThat(
            new ValidateDocumentUseCase(
                    new DssSignatureValidator(pki.trustServices()), java.time.Clock.systemUTC())
                .validate(once)
                .signatures())
        .singleElement()
        .satisfies(check -> assertThat(check.isValidLongTerm()).isTrue());

    PdfDocument twice =
        useCase(secondSigner.trustServices())
            .sign(SignatureRequest.of(once, secondSigner.signingKey()), secondSigner.token());
    assertThat(twice.size()).isGreaterThan(once.size());
  }

  @Test
  void neverReturnsADocumentWhenRevocationCannotBeChecked() {
    TestPki pki = TestPki.create();

    assertThatThrownBy(() ->
            useCase(pki.trustServicesWithoutRevocation())
                .sign(SignatureRequest.of(unsigned, pki.signingKey()), pki.token()))
        .isInstanceOf(SigningException.class);
  }
}
