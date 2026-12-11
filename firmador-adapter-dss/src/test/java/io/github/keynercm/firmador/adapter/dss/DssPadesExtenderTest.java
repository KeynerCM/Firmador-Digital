package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Ampliación a LTA de firmas sin validez a largo plazo (RF-09) con la PKI de prueba. */
class DssPadesExtenderTest {

  private static PdfDocument sign(TestPki pki, PdfDocument document, SignatureLevel level) {
    return new DssPadesSigner(pki.trustServices())
        .sign(
            SignatureRequest.of(document, pki.signingKey()), Optional.empty(), pki.token(), level);
  }

  private static ValidationReport validate(TestPki pki, PdfDocument document) {
    return new DssSignatureValidator(pki.trustServices()).validate(document);
  }

  @Test
  void extendsABasicSignatureWithoutTimestampToLta() {
    TestPki pki = TestPki.create();
    PdfDocument basic = sign(pki, TestDocuments.blankPdf("basica.pdf"), SignatureLevel.B_B);
    String id = validate(pki, basic).signatures().getFirst().id();

    PdfDocument extended =
        new DssPadesExtender(pki.trustServices()).extend(basic, SignatureLevel.B_LTA);

    ValidationReport report = validate(pki, extended);
    assertThat(report.signatures()).hasSize(1);
    SignatureCheck check = report.signatures().getFirst();
    assertThat(check.id()).isEqualTo(id);
    assertThat(check.level()).contains(SignatureLevel.B_LTA);
    assertThat(check.indication()).isEqualTo(Indication.TOTAL_PASSED);
    assertThat(check.isValidLongTerm()).isTrue();
    assertThat(check.details().orElseThrow().certifiedTime()).isPresent();
    assertThat(extended.name()).isEqualTo("basica.pdf");
  }

  @Test
  void extendsEverySignatureOfACosignedDocument() {
    TestPki pki = TestPki.create();
    PdfDocument once = sign(pki, TestDocuments.blankPdf("dos.pdf"), SignatureLevel.B_T);
    PdfDocument twice = sign(pki, once, SignatureLevel.B_T);

    PdfDocument extended =
        new DssPadesExtender(pki.trustServices()).extend(twice, SignatureLevel.B_LTA);

    assertThat(validate(pki, extended).signatures())
        .hasSize(2)
        .allMatch(SignatureCheck::isValidLongTerm);
  }

  @Test
  void keepsTheOriginalBytesAsTheFirstRevision() {
    TestPki pki = TestPki.create();
    PdfDocument basic = sign(pki, TestDocuments.blankPdf("rev.pdf"), SignatureLevel.B_B);

    byte[] extended =
        new DssPadesExtender(pki.trustServices()).extend(basic, SignatureLevel.B_LTA).content();

    byte[] original = basic.content();
    assertThat(extended.length).isGreaterThan(original.length);
    assertThat(java.util.Arrays.equals(extended, 0, original.length, original, 0, original.length))
        .isTrue();
  }

  @Test
  void failsWithoutRevocationData() {
    TestPki pki = TestPki.create();
    PdfDocument basic = sign(pki, TestDocuments.blankPdf("sin-crl.pdf"), SignatureLevel.B_B);

    assertThatThrownBy(() ->
            new DssPadesExtender(pki.trustServicesWithoutRevocation())
                .extend(basic, SignatureLevel.B_LTA))
        .isInstanceOf(SigningException.class);
  }

  @Test
  void refusesLevelsWithoutTrustedTime() {
    TestPki pki = TestPki.create();

    assertThatThrownBy(() ->
            new DssPadesExtender(pki.trustServices())
                .extend(TestDocuments.blankPdf("x.pdf"), SignatureLevel.B_B))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
