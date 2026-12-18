package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Optional;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Firma PAdES-BASELINE-LTA de punta a punta con la PKI de prueba en memoria: sin red ni tarjeta.
 *
 * <p>Cubre el nivel que exige la ADR 0003 y la falla segura ante revocación, vencimiento y falta de
 * datos de validación.
 */
class DssPadesSignerLtaTest {

  private static PdfDocument unsigned;

  @BeforeAll
  static void createDocument() throws IOException {
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      document.addPage(new PDPage());
      document.save(out);
      unsigned = PdfDocument.of("prueba.pdf", out.toByteArray());
    }
  }

  private static PdfDocument signLta(TestPki pki, DssTrustServices services) {
    SignatureRequest request =
        new SignatureRequest(
            unsigned, pki.signingKey(), Optional.of("Prueba LTA"), Optional.of("San José"));
    return new DssPadesSigner(services)
        .sign(request, Optional.empty(), pki.token(), SignatureLevel.B_LTA);
  }

  @Test
  void signsAtLtaWithoutNetworkAndValidatesAsLongTerm() {
    TestPki pki = TestPki.create();

    PdfDocument signed = signLta(pki, pki.trustServices());
    ValidationReport report = new DssSignatureValidator(pki.trustServices()).validate(signed);

    assertThat(report.signatures()).hasSize(1);
    SignatureCheck check = report.signatures().getFirst();
    assertThat(check.level()).contains(SignatureLevel.B_LTA);
    assertThat(check.indication()).isEqualTo(Indication.TOTAL_PASSED);
    assertThat(check.isValidLongTerm()).isTrue();
  }

  @Test
  void refusesToSignWithARevokedCertificate() {
    TestPki pki = TestPki.withRevokedSigner();

    assertThatThrownBy(() -> signLta(pki, pki.trustServices()))
        .isInstanceOf(SigningException.class);
  }

  @Test
  void refusesToSignWithAnExpiredCertificate() {
    TestPki pki = TestPki.withExpiredSigner();

    assertThatThrownBy(() -> signLta(pki, pki.trustServices()))
        .isInstanceOf(SigningException.class);
  }

  @Test
  void refusesToSignWithoutRevocationData() {
    TestPki pki = TestPki.create();

    assertThatThrownBy(() -> signLta(pki, pki.trustServicesWithoutRevocation()))
        .isInstanceOf(SigningException.class);
  }

  @Test
  void refusesTimestampsFromAnAuthorityOutsideTheTrustedRoot() {
    TestPki pki = TestPki.create();
    TestPki unknownTsa = TestPki.create();

    // Una TSA elegida en los ajustes que no encadena a la raíz no debe producir una firma.
    assertThatThrownBy(() -> signLta(pki, pki.trustServicesWithTimestampsFrom(unknownTsa)))
        .isInstanceOf(SigningException.class);
  }

  @Test
  void aTimestampFromARevokedAuthorityIsNotShownAsCertifiedTime() {
    // Auditoría SEC-A6 (v1) y v2: el sello de una TSA revocada se mostraba como válido.
    TestPki pki = TestPki.create();
    PdfDocument signed =
        new DssPadesSigner(pki.trustServices())
            .sign(
                SignatureRequest.of(unsigned, pki.signingKey()),
                Optional.empty(),
                pki.token(),
                SignatureLevel.B_T);

    ValidationReport report =
        new DssSignatureValidator(pki.trustServicesWithRevokedTimestampAuthority())
            .validate(signed);

    SignatureCheck check = report.signatures().getFirst();
    assertThat(check.details().orElseThrow().timestamps())
        .isNotEmpty()
        .allSatisfy(timestamp -> assertThat(timestamp.valid()).isFalse());
    assertThat(check.isValidLongTerm()).isFalse();
  }

  @Test
  void detectsADocumentModifiedAfterSigning() {
    TestPki pki = TestPki.create();
    byte[] content = signLta(pki, pki.trustServices()).content();
    // Altera un byte del comentario binario de la cabecera, que está dentro del rango firmado.
    content[10] = (byte) (content[10] ^ 0x01);

    ValidationReport report =
        new DssSignatureValidator(pki.trustServices())
            .validate(PdfDocument.of("alterado.pdf", content));

    assertThat(report.signatures()).hasSize(1);
    assertThat(report.signatures().getFirst().indication()).isEqualTo(Indication.TOTAL_FAILED);
    assertThat(report.signatures().getFirst().isValidLongTerm()).isFalse();
  }

  @Test
  void signatureFromAnotherPkiIsNotTrusted() {
    TestPki signerPki = TestPki.create();
    TestPki otherPki = TestPki.create();
    PdfDocument signed = signLta(signerPki, signerPki.trustServices());

    ValidationReport report = new DssSignatureValidator(otherPki.trustServices()).validate(signed);

    assertThat(report.signatures().getFirst().indication()).isNotEqualTo(Indication.TOTAL_PASSED);
  }
}
