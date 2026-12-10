package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import eu.europa.esig.dss.model.x509.CertificateToken;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TrustAnchorsTest {

  @Test
  void loadsThePinnedCostaRicaNationalRoot() {
    CertificateToken root = TrustAnchors.nationalRoot();

    assertThat(root.getSubject().getRFC2253()).contains("CN=CA RAIZ NACIONAL - COSTA RICA v2");
    assertThat(root.isSelfSigned()).isTrue();
    assertThat(TrustAnchors.sha256Hex(root.getEncoded()))
        .isEqualTo(TrustAnchors.NATIONAL_ROOT_SHA256);
  }

  @Test
  void computesSha256AsLowercaseHex() {
    assertThat(TrustAnchors.sha256Hex("abc".getBytes(StandardCharsets.US_ASCII)))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }
}
