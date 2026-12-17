package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.SigningKey;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Prueba el camino PKCS#11 real contra SoftHSM, un token criptográfico por software.
 *
 * <p>Solo se ejecuta cuando la CI (o el desarrollador) prepara un token y define {@code
 * FIRMADOR_PKCS11_LIBRARY} y {@code FIRMADOR_PKCS11_PIN} (y, opcionalmente, {@code
 * FIRMADOR_PKCS11_SLOT}). El PIN es de un token de prueba desechable.
 */
@EnabledIfEnvironmentVariable(named = "FIRMADOR_PKCS11_LIBRARY", matches = ".+")
class Pkcs11SoftHsmIntegrationTest {

  private static DssSignatureToken openToken() {
    return openToken(new ArrayList<>());
  }

  private static DssSignatureToken openToken(List<char[]> handedOut) {
    Path library = Path.of(System.getenv("FIRMADOR_PKCS11_LIBRARY"));
    String pin = System.getenv("FIRMADOR_PKCS11_PIN");
    String slot = System.getenv("FIRMADOR_PKCS11_SLOT");
    OptionalInt slotId =
        slot == null || slot.isBlank()
            ? OptionalInt.empty()
            : OptionalInt.of(Integer.parseInt(slot));
    return DssSignatureToken.pkcs11(
        library,
        () -> {
          char[] value = pin.toCharArray();
          handedOut.add(value);
          return value;
        },
        slotId);
  }

  @Test
  void wipesThePinFromMemoryOnceTheCardHasUsedIt() {
    List<char[]> handedOut = new ArrayList<>();
    try (DssSignatureToken token = openToken(handedOut)) {
      assertThat(token.signingKeys()).isNotEmpty();

      // La sesión con la tarjeta sigue abierta, pero el PIN ya no está en la memoria.
      assertThat(handedOut).isNotEmpty();
      assertThat(handedOut).allSatisfy(value -> assertThat(value).containsOnly('\0'));
    }
  }

  @Test
  void listsTheSigningKeyAndSignsThroughPkcs11() throws GeneralSecurityException {
    byte[] data = "firmado por PKCS#11".getBytes(StandardCharsets.UTF_8);
    try (DssSignatureToken token = openToken()) {
      List<SigningKey> keys = token.signingKeys();

      assertThat(keys).isNotEmpty();
      SigningKey key = keys.stream().filter(SigningKey::nonRepudiation).findFirst().orElseThrow();
      assertThat(key.subjectName()).isEqualTo("PERSONA PKCS11 DE PRUEBA (FIRMA)");

      byte[] signatureValue = token.sign(key, data, DigestAlgorithm.SHA256);

      X509Certificate certificate =
          (X509Certificate)
              CertificateFactory.getInstance("X.509")
                  .generateCertificate(new ByteArrayInputStream(key.signingCertificate().der()));
      Signature verifier = Signature.getInstance("SHA256withRSA");
      verifier.initVerify(certificate.getPublicKey());
      verifier.update(data);
      assertThat(verifier.verify(signatureValue)).isTrue();
    }
  }
}
