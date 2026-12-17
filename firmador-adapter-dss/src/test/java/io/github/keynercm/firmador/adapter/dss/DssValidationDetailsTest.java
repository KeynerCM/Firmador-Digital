package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Detalle de la validación (RF-08) con la PKI de prueba: cadena, integridad, revocación y sellos.
 */
class DssValidationDetailsTest {

  private static TestPki pki;
  private static PdfDocument signedOnce;

  @BeforeAll
  static void sign() {
    pki = TestPki.create();
    signedOnce = sign(TestDocuments.blankPdf("detalle.pdf"), SignatureLevel.B_LTA);
  }

  private static PdfDocument sign(PdfDocument document, SignatureLevel level) {
    return new DssPadesSigner(pki.trustServices())
        .sign(
            SignatureRequest.of(document, pki.signingKey()), Optional.empty(), pki.token(), level);
  }

  private static SignatureDetails details(SignatureCheck check) {
    return check.details().orElseThrow();
  }

  @Test
  void reportsTheCertificateChainUpToTheTrustedRoot() {
    SignatureDetails details = details(validate(signedOnce).signatures().getFirst());

    assertThat(details.chainTrusted()).isTrue();
    assertThat(details.certificateChain())
        .extracting(CertificateInfo::commonName)
        .containsExactly("PERSONA DE PRUEBA (FIRMA)", "CA RAIZ DE PRUEBA");
    CertificateInfo signer = details.signer().orElseThrow();
    assertThat(signer.issuerName()).isEqualTo("CA RAIZ DE PRUEBA");
    assertThat(signer.serialNumber()).isNotBlank();
    assertThat(signer.isValidAt(Instant.now())).isTrue();
  }

  @Test
  void reportsIntegrityRevocationAndTimestamps() {
    SignatureDetails details = details(validate(signedOnce).signatures().getFirst());

    assertThat(details.signatureIntact()).isTrue();
    assertThat(details.signedDataIntact()).isTrue();
    assertThat(details.revocation().status()).isEqualTo(RevocationInfo.Status.GOOD);
    assertThat(details.revocation().source()).contains("CRL");
    assertThat(details.timestamps())
        .extracting(TimestampInfo::kind)
        .contains(TimestampInfo.Kind.SIGNATURE, TimestampInfo.Kind.DOCUMENT);
    assertThat(details.timestamps()).allMatch(TimestampInfo::valid);
    assertThat(details.timestamps())
        .extracting(TimestampInfo::producer)
        .containsOnly("TSA DE PRUEBA");
    assertThat(details.certifiedTime().orElseThrow())
        .isBetween(Instant.now().minus(Duration.ofMinutes(10)), Instant.now());
    assertThat(details.laterChanges()).isEmpty();
    assertThat(details.errors()).isEmpty();
  }

  @Test
  void aSecondSignatureIsReportedAsAnAllowedLaterChange() {
    PdfDocument cosigned = sign(signedOnce, SignatureLevel.B_LTA);

    ValidationReport report = validate(cosigned);

    assertThat(report.signatures()).hasSize(2);
    SignatureCheck first =
        report.signatures().stream()
            .filter(check -> signedOnceIds().contains(check.id()))
            .findFirst()
            .orElseThrow();
    assertThat(details(first).laterChanges())
        .contains(LaterChange.OTHER_SIGNATURES)
        .doesNotContain(LaterChange.FORM_FILL);
    assertThat(details(first).hasSuspiciousChanges()).isFalse();
    assertThat(first.isValidLongTerm()).isTrue();
  }

  @Test
  void aTamperedDocumentReportsBrokenIntegrity() {
    byte[] content = signedOnce.content();
    content[10] = (byte) (content[10] ^ 0x01);

    SignatureDetails details =
        details(validate(PdfDocument.of("alterado.pdf", content)).signatures().getFirst());

    assertThat(details.signedDataIntact()).isFalse();
    assertThat(details.errors()).isNotEmpty();
  }

  @Test
  void aSignatureWithoutTimestampHasNoCertifiedTime() {
    PdfDocument basic = sign(TestDocuments.blankPdf("basica.pdf"), SignatureLevel.B_B);

    SignatureCheck check = validate(basic).signatures().getFirst();

    assertThat(check.level()).contains(SignatureLevel.B_B);
    assertThat(details(check).timestamps()).isEmpty();
    assertThat(details(check).certifiedTime()).isEmpty();
    assertThat(check.verdict()).isNotEqualTo(SignatureCheck.Verdict.VALID_LONG_TERM);
  }

  private static java.util.Set<String> signedOnceIds() {
    return validate(signedOnce).signatureIds();
  }

  private static ValidationReport validate(PdfDocument document) {
    return new DssSignatureValidator(pki.trustServices()).validate(document);
  }
}
