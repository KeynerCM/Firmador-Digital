package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.europa.esig.dss.enumerations.SignatureAlgorithm;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.util.Optional;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Pruebas sin red: firma en nivel B-B con un certificado autofirmado de prueba.
 *
 * <p>Los niveles con sello de tiempo y LTV se prueban contra la TSA SINPE con la tarjeta real (fase
 * 1) y con una PKI de prueba local (fase 2).
 */
class DssPadesSignerTest {

  /** Sin TSA ni fuentes de revocación: solo sirve para el nivel B-B. */
  private static final DssTrustServices OFFLINE =
      DssTrustServices.builder().trustAnchor(TrustAnchors.nationalRoot()).build();

  private static TestTokens.SoftwareToken token;
  private static PdfDocument unsigned;

  @BeforeAll
  static void setUp() throws IOException, GeneralSecurityException {
    token = TestTokens.signingTestToken();
    unsigned = PdfDocument.of("prueba.pdf", blankPdf());
  }

  private static byte[] blankPdf() throws IOException {
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      document.addPage(new PDPage());
      document.save(out);
      return out.toByteArray();
    }
  }

  @Test
  void producesAPadesSignatureThatTheValidatorRecognises() {
    DssPadesSigner signer = new DssPadesSigner(OFFLINE);
    SignatureRequest request =
        new SignatureRequest(unsigned, token.key(), Optional.of("Prueba"), Optional.of("Limón"));

    PdfDocument signed = signer.sign(request, Optional.empty(), token, SignatureLevel.B_B);
    ValidationReport report = new DssSignatureValidator(OFFLINE).validate(signed);

    assertThat(signed.name()).isEqualTo("prueba.pdf");
    assertThat(signed.size())
        .isGreaterThan(unsigned.size() + DssPadesSigner.SIGNATURE_CONTENT_SIZE);
    assertThat(report.signatures()).hasSize(1);
    SignatureCheck check = report.signatures().getFirst();
    assertThat(check.level()).contains(SignatureLevel.B_B);
    assertThat(check.signerName()).contains("PERSONA DE PRUEBA");
    assertThat(check.signingTime()).isPresent();
    // Autofirmado: no encadena a la raíz de Costa Rica, así que no puede ser TOTAL_PASSED.
    assertThat(check.indication()).isNotEqualTo(Indication.TOTAL_PASSED);
    assertThat(check.isValidLongTerm()).isFalse();
  }

  @Test
  void keepsExistingSignaturesWhenSigningAgain() {
    DssPadesSigner signer = new DssPadesSigner(OFFLINE);
    DssSignatureValidator validator = new DssSignatureValidator(OFFLINE);

    PdfDocument once =
        signer.sign(
            SignatureRequest.of(unsigned, token.key()),
            Optional.empty(),
            token,
            SignatureLevel.B_B);
    PdfDocument twice =
        signer.sign(
            SignatureRequest.of(once, token.key()), Optional.empty(), token, SignatureLevel.B_B);

    ValidationReport first = validator.validate(once);
    ValidationReport second = validator.validate(twice);
    assertThat(second.signatures()).hasSize(2);
    assertThat(second.signaturesNotIn(first)).hasSize(1);
  }

  @Test
  void refusesAnAuthenticationCertificate() {
    // Auditoría SEC-M10: el adaptador también lo revisa, no solo el caso de uso.
    TestPki pki = TestPki.withAuthenticationSigner();
    SignatureToken authentication = pki.token();
    DssPadesSigner signer = new DssPadesSigner(OFFLINE);

    assertThatThrownBy(() ->
            signer.sign(
                SignatureRequest.of(unsigned, pki.signingKey()),
                Optional.empty(),
                authentication,
                SignatureLevel.B_B))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("autenticación");
  }

  @Test
  void refusesTimestampedLevelsWithoutATimestampAuthority() {
    DssPadesSigner signer = new DssPadesSigner(OFFLINE);

    assertThatThrownBy(() ->
            signer.sign(
                SignatureRequest.of(unsigned, token.key()),
                Optional.empty(),
                token,
                SignatureLevel.B_LTA))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("sellado de tiempo");
  }

  @Test
  void validatorReportsNoSignaturesForAnUnsignedDocument() {
    assertThat(new DssSignatureValidator(OFFLINE).validate(unsigned).signatures()).isEmpty();
  }

  @Test
  void signsWithTheDigestThatTheCardIsAskedFor() throws GeneralSecurityException {
    var rsa = KeyPairGenerator.getInstance("RSA");
    rsa.initialize(2048);
    var ec = KeyPairGenerator.getInstance("EC");

    assertThat(DssPadesSigner.signatureAlgorithm(rsa.generateKeyPair().getPublic()))
        .isEqualTo(SignatureAlgorithm.RSA_SHA256);
    assertThat(DssPadesSigner.signatureAlgorithm(ec.generateKeyPair().getPublic()))
        .isEqualTo(SignatureAlgorithm.ECDSA_SHA256);
  }

  @Test
  void keysThatCannotSignWithThatDigestAreRefusedBeforeUsingTheCard()
      throws GeneralSecurityException {
    var eddsa = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPublic();
    var exchange = KeyPairGenerator.getInstance("X25519").generateKeyPair().getPublic();

    assertThatThrownBy(() -> DssPadesSigner.signatureAlgorithm(eddsa))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("EdDSA");
    assertThatThrownBy(() -> DssPadesSigner.signatureAlgorithm(exchange))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("XDH");
  }
}
