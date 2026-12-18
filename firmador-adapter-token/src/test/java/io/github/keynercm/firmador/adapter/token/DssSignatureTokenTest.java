package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.europa.esig.dss.token.Pkcs12SignatureToken;
import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Prueba el adaptador con almacenes PKCS#12 de prueba en lugar de una tarjeta real. */
class DssSignatureTokenTest {

  private static DssSignatureToken tokenFrom(String resource) throws IOException {
    try (InputStream in = DssSignatureTokenTest.class.getResourceAsStream(resource)) {
      assertThat(in).as("recurso de prueba " + resource).isNotNull();
      return new DssSignatureToken(
          new Pkcs12SignatureToken(in, new KeyStore.PasswordProtection("test".toCharArray())));
    }
  }

  private static X509Certificate parse(EncodedCertificate certificate)
      throws GeneralSecurityException {
    return (X509Certificate)
        CertificateFactory.getInstance("X.509")
            .generateCertificate(new ByteArrayInputStream(certificate.der()));
  }

  @Test
  void describesTheSigningKeyFromItsCertificate() throws IOException {
    try (DssSignatureToken token = tokenFrom("firma-prueba.p12")) {
      List<SigningKey> keys = token.signingKeys();

      assertThat(keys).hasSize(1);
      SigningKey key = keys.getFirst();
      assertThat(key.subjectName()).isEqualTo("PERSONA DE PRUEBA (FIRMA)");
      assertThat(key.nonRepudiation()).isTrue();
      assertThat(key.id()).startsWith("C-");
      assertThat(key.isValidAt(Instant.now())).isTrue();
      assertThat(key.certificateChain()).hasSize(1);
    }
  }

  @Test
  void authenticationCertificatesAreNotMarkedForNonRepudiation() throws IOException {
    try (DssSignatureToken token = tokenFrom("autenticacion-prueba.p12")) {
      assertThat(token.signingKeys().getFirst().nonRepudiation()).isFalse();
    }
  }

  @Test
  void producesASignatureVerifiableWithTheCertificate()
      throws IOException, GeneralSecurityException {
    byte[] data = "datos a firmar".getBytes(StandardCharsets.UTF_8);
    try (DssSignatureToken token = tokenFrom("firma-prueba.p12")) {
      SigningKey key = token.signingKeys().getFirst();

      byte[] signatureValue = token.sign(key, data, DigestAlgorithm.SHA256);

      Signature verifier = Signature.getInstance("SHA256withRSA");
      verifier.initVerify(parse(key.signingCertificate()).getPublicKey());
      verifier.update(data);
      assertThat(verifier.verify(signatureValue)).isTrue();
    }
  }

  @Test
  void closingTwiceClosesTheLibraryOnce() throws IOException {
    java.util.concurrent.atomic.AtomicInteger closes =
        new java.util.concurrent.atomic.AtomicInteger();
    DssSignatureToken token;
    try (InputStream in = DssSignatureTokenTest.class.getResourceAsStream("firma-prueba.p12")) {
      token =
          new DssSignatureToken(
              new Pkcs12SignatureToken(in, new KeyStore.PasswordProtection("test".toCharArray())) {
                @Override
                public void close() {
                  closes.incrementAndGet();
                  super.close();
                }
              });
    }

    token.close();
    token.close();

    assertThat(closes).hasValue(1);
  }

  @Test
  void refusesKeysThatDoNotComeFromTheToken() throws IOException {
    try (DssSignatureToken token = tokenFrom("firma-prueba.p12")) {
      SigningKey real = token.signingKeys().getFirst();
      SigningKey unknown =
          new SigningKey(
              "C-OTRA",
              real.subjectName(),
              real.notBefore(),
              real.notAfter(),
              true,
              real.certificateChain());

      assertThatThrownBy(() -> token.sign(unknown, new byte[] {1}, DigestAlgorithm.SHA256))
          .isInstanceOf(SigningException.class)
          .hasMessageContaining("ya no está disponible");
    }
  }
}
