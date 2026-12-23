package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.europa.esig.dss.model.DSSException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.junit.jupiter.api.Test;

/** Conexiones a direcciones que vienen de documentos ajenos (auditoría SEC-C1, SEC-A1). */
class SafeNetworkTest {

  @Test
  void onlyPublicAddressesAreUsed() throws UnknownHostException {
    for (String internal :
        new String[] {
          "127.0.0.1",
          "10.1.2.3",
          "172.16.0.1",
          "192.168.1.1",
          "169.254.169.254",
          "0.0.0.0",
          "100.64.0.1",
          "224.0.0.1",
          "::1",
          "fe80::1",
          "fd00::1",
          "198.18.0.1",
          "198.19.255.254",
          "240.0.0.1",
          "255.255.255.255",
          "192.0.0.8",
          "192.0.2.1",
          "64:ff9b::a9fe:a9fe",
          "64:ff9b:1::7f00:1",
          "::a9fe:a9fe",
          "2002:c0a8:0101::1",
          "2002:7f00:0001::1",
          "2001:0:4136:e378:8000:63bf:3fff:fdd2",
          "2001:db8::1"
        }) {
      assertThat(SafeNetwork.PublicOnlyDnsResolver.isPublic(InetAddress.getByName(internal)))
          .as(internal)
          .isFalse();
    }
    assertThat(SafeNetwork.PublicOnlyDnsResolver.isPublic(InetAddress.getByName("201.195.1.1")))
        .isTrue();
    for (String external :
        new String[] {"2606:4700:4700::1111", "64:ff9b::c9c3:0101", "2002:c9c3:0101::1"}) {
      assertThat(SafeNetwork.PublicOnlyDnsResolver.isPublic(InetAddress.getByName(external)))
          .as(external)
          .isTrue();
    }
    assertThatThrownBy(() -> SafeNetwork.PublicOnlyDnsResolver.INSTANCE.resolve("127.0.0.1"))
        .isInstanceOf(UnknownHostException.class);
  }

  @Test
  void localFilesLdapAndFtpAreNeverQueried() {
    var loader = SafeNetwork.documentLoader(1_000);

    assertThatThrownBy(() -> loader.get("file:///C:/Windows/win.ini"))
        .isInstanceOf(DSSException.class);
    assertThatThrownBy(() -> loader.get("file://servidor/recurso/ca.crt"))
        .isInstanceOf(DSSException.class);
    assertThatThrownBy(() -> loader.get("ldap://servidor/cn=ca?cACertificate"))
        .isInstanceOf(DSSException.class);
    assertThatThrownBy(() -> loader.get("ftp://servidor/ca.crt")).isInstanceOf(DSSException.class);
    assertThatThrownBy(() -> SafeNetwork.ocspLoader(1_000).get("file:///etc/passwd"))
        .isInstanceOf(DSSException.class);
  }

  @Test
  void neverConnectsToTheLocalMachineOrTheCloudMetadataService() {
    var loader = SafeNetwork.documentLoader(1_000);

    assertThatThrownBy(() -> loader.get("http://127.0.0.1:9/ca.crt"))
        .hasStackTraceContaining("no es una dirección pública");
    assertThatThrownBy(() -> loader.get("http://169.254.169.254/latest/meta-data/"))
        .hasStackTraceContaining("no es una dirección pública");
    assertThat(loader.isRedirectsEnabled()).isFalse();
  }

  @Test
  void ocspQueriesOnlyGoToPublicHttpAddresses() {
    var loader = SafeNetwork.ocspLoader(1_000);
    byte[] request = new byte[] {0x30, 0x00};

    assertThatThrownBy(() -> loader.post("http://127.0.0.1:9/ocsp", request))
        .hasStackTraceContaining("no es una dirección pública");
    assertThatThrownBy(() -> loader.post("http://[::1]:9/ocsp", request))
        .hasStackTraceContaining("no es una dirección pública");
    assertOnlyHttp(loader, request);
    assertThat(loader.isRedirectsEnabled()).isFalse();
  }

  @Test
  void theTimestampAuthorityConnectionHasNoRedirectsAndOnlyHttp() {
    // La TSA la elige el usuario y puede ser interna: no se filtran direcciones, pero sí
    // protocolos.
    var loader = SafeNetwork.timestampLoader(1_000);

    assertOnlyHttp(loader, new byte[] {0x30, 0x00});
    assertThat(loader.isRedirectsEnabled()).isFalse();
  }

  @Test
  void issuerCertificatesUseTheSmallLimit() {
    var loader = SafeNetwork.certificateLoader(1_000);

    assertThatThrownBy(() -> loader.get("http://169.254.169.254/ca.crt"))
        .hasStackTraceContaining("no es una dirección pública");
    assertThat(loader.isRedirectsEnabled()).isFalse();
  }

  @Test
  void responsesHaveAMaximumSize() throws IOException {
    var handler = new SafeNetwork.BoundedResponseHandler(4);

    assertThat(handler.getContent(new ByteArrayEntity(new byte[4], ContentType.DEFAULT_BINARY)))
        .hasSize(4);
    assertThatThrownBy(
            () -> handler.getContent(new ByteArrayEntity(new byte[5], ContentType.DEFAULT_BINARY)))
        .isInstanceOf(IOException.class);
  }

  @Test
  void theDownloadDeadlinesNeverKeepTheProgramRunning() {
    // DSS 6.5.2 corta cada descarga que pasa de su tiempo total con un ejecutor propio por
    // cargador, de hilos que no son daemon y que nunca se cierran: al cerrar la ventana, el
    // proceso seguiría vivo. Los cuatro cargadores comparten uno de hilos daemon.
    var proxy = new NetworkProxy();
    var loaders =
        java.util.List.of(
            SafeNetwork.documentLoader(1_000, proxy),
            SafeNetwork.certificateLoader(1_000, proxy),
            SafeNetwork.ocspLoader(1_000, proxy),
            SafeNetwork.timestampLoader(1_000, proxy));

    for (var loader : loaders) {
      var deadlines = loader.getRequestTimeoutExecutor();
      assertThat(deadlines).isSameAs(loaders.getFirst().getRequestTimeoutExecutor());
      assertThat(deadlines.getThreadFactory().newThread(() -> {}).isDaemon()).isTrue();
      assertThat(deadlines.getRemoveOnCancelPolicy()).isTrue();
      assertThat(loader.getTimeoutRequest()).isPositive();
    }
  }

  /**
   * Otros protocolos nunca salen. En {@code get}, DSS 6.5.2 ya los rechaza por su cuenta (y si no,
   * lo hace {@link SafeNetwork}); en {@code post}, que usan OCSP y la TSA, Apache HttpClient solo
   * sabe enviar HTTP y HTTPS.
   */
  private static void assertOnlyHttp(
      eu.europa.esig.dss.service.http.commons.CommonsDataLoader loader, byte[] request) {
    for (String other : new String[] {"file:///etc/passwd", "ldap://ldap/x", "ftp://ftp/x"}) {
      assertThatThrownBy(() -> loader.get(other)).as(other).isInstanceOf(DSSException.class);
      assertThatThrownBy(() -> loader.post(other, request))
          .as(other)
          .isInstanceOf(RuntimeException.class);
    }
  }
}
