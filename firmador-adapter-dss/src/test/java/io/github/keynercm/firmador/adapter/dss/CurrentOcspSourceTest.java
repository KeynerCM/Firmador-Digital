package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.spi.DSSUtils;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SigningException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Respuestas OCSP viejas reenviadas por la red (riesgo aceptado del nonce, auditoría SEC-M3). */
class CurrentOcspSourceTest {

  private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");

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

  private static Date at(Duration offset) {
    return Date.from(NOW.plus(offset));
  }

  @Test
  void aResponseIsCurrentBetweenThisUpdateAndNextUpdate() {
    assertThat(CurrentOcspSource.isCurrent(at(Duration.ofHours(-1)), at(Duration.ofHours(1)), NOW))
        .isTrue();
    assertThat(CurrentOcspSource.isCurrent(at(Duration.ofDays(-3)), at(Duration.ofDays(-2)), NOW))
        .isFalse();
  }

  @Test
  void toleratesAFewMinutesOfClockDifference() {
    assertThat(CurrentOcspSource.isCurrent(at(Duration.ofMinutes(4)), null, NOW)).isTrue();
    assertThat(CurrentOcspSource.isCurrent(at(Duration.ofMinutes(6)), null, NOW)).isFalse();
    assertThat(
            CurrentOcspSource.isCurrent(at(Duration.ofHours(-2)), at(Duration.ofMinutes(-4)), NOW))
        .isTrue();
    assertThat(
            CurrentOcspSource.isCurrent(at(Duration.ofHours(-2)), at(Duration.ofMinutes(-6)), NOW))
        .isFalse();
  }

  @Test
  void withoutNextUpdateAResponseLastsOneDay() {
    assertThat(CurrentOcspSource.isCurrent(at(Duration.ofHours(-23)), null, NOW)).isTrue();
    assertThat(CurrentOcspSource.isCurrent(at(Duration.ofHours(-25)), null, NOW)).isFalse();
    assertThat(CurrentOcspSource.isCurrent(null, null, NOW)).isFalse();
  }

  @Test
  void anOldResponseIsDiscardedAsIfItHadNotArrived() {
    TestPki pki = TestPki.create();
    CertificateToken signer =
        DSSUtils.loadCertificate(pki.signingKey().certificateChain().getFirst().der());
    CertificateToken root =
        DSSUtils.loadCertificate(pki.signingKey().certificateChain().getLast().der());
    Instant now = Instant.now();

    var current =
        new CurrentOcspSource(pki.ocspSource(now.minusSeconds(60), now.plus(Duration.ofHours(1))));
    var replayed =
        new CurrentOcspSource(
            pki.ocspSource(now.minus(Duration.ofDays(30)), now.minus(Duration.ofDays(29))));

    assertThat(current.getRevocationToken(signer, root)).isNotNull();
    assertThat(replayed.getRevocationToken(signer, root)).isNull();
  }

  @Test
  void signingWithAnOldOcspResponseStopsAndWithACurrentOneSucceeds() {
    TestPki pki = TestPki.create();
    Instant now = Instant.now();
    SignatureRequest request = SignatureRequest.of(unsigned, pki.signingKey());

    DssTrustServices replayed =
        pki.trustServicesWithOcsp(
            new CurrentOcspSource(
                pki.ocspSource(now.minus(Duration.ofDays(30)), now.minus(Duration.ofDays(29)))));
    assertThatThrownBy(() ->
            new DssPadesSigner(replayed)
                .sign(request, Optional.empty(), pki.token(), SignatureLevel.B_LT))
        .isInstanceOf(SigningException.class);

    DssTrustServices current =
        pki.trustServicesWithOcsp(
            new CurrentOcspSource(
                pki.ocspSource(now.minusSeconds(60), now.plus(Duration.ofHours(1)))));
    assertThat(
            new DssPadesSigner(current)
                .sign(request, Optional.empty(), pki.token(), SignatureLevel.B_LT)
                .content())
        .isNotEmpty();
  }
}
