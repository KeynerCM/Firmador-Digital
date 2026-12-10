package io.github.keynercm.firmador.adapter.dss;

import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningKey;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.List;

/** Token de software sobre un PKCS#12 de prueba; reemplaza a la tarjeta en las pruebas. */
final class TestTokens {

  private TestTokens() {}

  static SoftwareToken signingTestToken() throws IOException, GeneralSecurityException {
    char[] password = "test".toCharArray();
    KeyStore store = KeyStore.getInstance("PKCS12");
    try (InputStream in = TestTokens.class.getResourceAsStream("firma-prueba.p12")) {
      store.load(in, password);
    }
    String alias = store.aliases().nextElement();
    X509Certificate certificate = (X509Certificate) store.getCertificate(alias);
    PrivateKey privateKey = (PrivateKey) store.getKey(alias, password);
    SigningKey key =
        new SigningKey(
            "prueba",
            "PERSONA DE PRUEBA (FIRMA)",
            certificate.getNotBefore().toInstant(),
            certificate.getNotAfter().toInstant(),
            true,
            List.of(EncodedCertificate.ofDer(certificate.getEncoded())));
    return new SoftwareToken(key, privateKey);
  }

  /** Implementación del puerto con una llave en memoria. */
  static final class SoftwareToken implements SignatureToken {
    private final SigningKey key;
    private final PrivateKey privateKey;

    SoftwareToken(SigningKey key, PrivateKey privateKey) {
      this.key = key;
      this.privateKey = privateKey;
    }

    SigningKey key() {
      return key;
    }

    @Override
    public List<SigningKey> signingKeys() {
      return List.of(key);
    }

    @Override
    public byte[] sign(SigningKey signingKey, byte[] dataToSign, DigestAlgorithm digestAlgorithm) {
      try {
        Signature signature =
            Signature.getInstance(digestAlgorithm.javaName().replace("-", "") + "withRSA");
        signature.initSign(privateKey);
        signature.update(dataToSign);
        return signature.sign();
      } catch (GeneralSecurityException e) {
        throw new IllegalStateException(e);
      }
    }

    @Override
    public void close() {
      // Nada que liberar.
    }
  }
}
