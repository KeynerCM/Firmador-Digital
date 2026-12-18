package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Proxy opcional de Ajustes: por dónde salen las consultas y qué sigue prohibido. */
@Timeout(60)
class NetworkProxyTest {

  @Test
  void queriesGoThroughTheProxyEvenWhenTheProxyIsInTheLocalNetwork() throws IOException {
    try (FakeProxy fake = new FakeProxy()) {
      NetworkProxy proxy = fake.proxy();

      byte[] crl = SafeNetwork.documentLoader(10_000, proxy).get("http://8.8.8.8/raiz.crl");

      assertThat(new String(crl, StandardCharsets.US_ASCII)).isEqualTo("abc");
      assertThat(fake.requests()).containsExactly("GET http://8.8.8.8/raiz.crl HTTP/1.1");
    }
  }

  @Test
  void throughTheProxyAddressesFromDocumentsMustStillBePublic() throws IOException {
    try (FakeProxy fake = new FakeProxy()) {
      NetworkProxy proxy = fake.proxy();
      var documents = SafeNetwork.documentLoader(10_000, proxy);
      var ocsp = SafeNetwork.ocspLoader(10_000, proxy);

      assertThatThrownBy(() -> documents.get("http://127.0.0.1:9/ca.crt"))
          .hasStackTraceContaining("no es una dirección pública");
      assertThatThrownBy(() -> documents.get("http://169.254.169.254/latest/meta-data/"))
          .hasStackTraceContaining("no es una dirección pública");
      assertThatThrownBy(() -> ocsp.post("http://[::1]/ocsp", new byte[] {1}))
          .hasStackTraceContaining("no es una dirección pública");
      assertThat(fake.requests()).isEmpty();
    }
  }

  @Test
  void theTimestampAuthorityAlsoGoesThroughTheProxyAndMayBeInternal() throws IOException {
    try (FakeProxy fake = new FakeProxy()) {
      byte[] response =
          SafeNetwork.timestampLoader(10_000, fake.proxy())
              .post("http://10.1.2.3/tsa", new byte[] {1, 2, 3});

      assertThat(new String(response, StandardCharsets.US_ASCII)).isEqualTo("abc");
      assertThat(fake.requests()).containsExactly("POST http://10.1.2.3/tsa HTTP/1.1");
    }
  }

  @Test
  void withoutTheProxyTheLocalProxyAddressIsJustAnotherInternalAddress() throws IOException {
    try (FakeProxy fake = new FakeProxy()) {
      NetworkProxy proxy = fake.proxy();
      proxy.clear();

      assertThatThrownBy(() ->
              SafeNetwork.documentLoader(10_000, proxy)
                  .get("http://127.0.0.1:" + fake.port() + "/ca.crt"))
          .hasStackTraceContaining("no es una dirección pública");
      assertThat(fake.requests()).isEmpty();
    }
  }

  @Test
  void onlyTheProxyNameMayResolveToAnInternalAddress() throws IOException {
    NetworkProxy proxy = new NetworkProxy();
    proxy.use(new NetworkProxy.Address("LOCALHOST", 3128));
    var resolver = new SafeNetwork.PublicOrProxyResolver(proxy);

    assertThat(resolver.resolve("localhost")).allMatch(InetAddress::isLoopbackAddress);
    assertThatThrownBy(() -> resolver.resolve("127.0.0.1"))
        .hasMessageContaining("no es una dirección pública");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"", "proxy empresa", "http://proxy", "proxy/x", "usuario@proxy", "[::1]", "á.cr"})
  void rejectsServersThatAreNotANameOrAnAddress(String host) {
    assertThatThrownBy(() -> new NetworkProxy.Address(host, 8080))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1, 65_536})
  void rejectsPortsOutOfRange(int port) {
    assertThatThrownBy(() -> new NetworkProxy.Address("proxy.empresa.cr", port))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void acceptsNamesAndAddresses() {
    assertThat(new NetworkProxy.Address("proxy.empresa.cr", 8080).host())
        .isEqualTo("proxy.empresa.cr");
    assertThat(new NetworkProxy.Address("10.0.0.5", 1).port()).isEqualTo(1);
    assertThat(new NetworkProxy.Address("fe80::1", 65_535).host()).isEqualTo("fe80::1");
    assertThat(NetworkProxy.configFor(java.util.Optional.empty())).isNull();
  }

  @Test
  void productionServicesStartWithoutAProxyAndCanSwitchIt() {
    DssTrustServices services = DssTrustServices.costaRica();
    assertThat(services.proxy()).isEmpty();

    services.useProxy("proxy.empresa.cr", 8080);
    assertThat(services.proxy()).contains("proxy.empresa.cr:8080");

    services.useDirectConnection();
    assertThat(services.proxy()).isEmpty();
    assertThatThrownBy(() -> services.useProxy("proxy empresa", 8080))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void servicesWithoutNetworkHaveNoProxy() {
    DssTrustServices offline = TestPki.create().trustServices();

    assertThat(offline.proxy()).isEmpty();
    assertThatThrownBy(() -> offline.useProxy("proxy.empresa.cr", 8080))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(offline::useDirectConnection).isInstanceOf(IllegalStateException.class);
  }

  /**
   * Proxy HTTP mínimo en el propio equipo: anota la línea de cada pedido y responde «abc». Así se
   * prueba sin red que la consulta salió por el proxy y hacia dónde iba.
   */
  private static final class FakeProxy implements AutoCloseable {
    private final ServerSocket server;
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final Thread thread;

    FakeProxy() throws IOException {
      server = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
      thread = Thread.ofVirtual().start(this::serve);
    }

    NetworkProxy proxy() {
      NetworkProxy proxy = new NetworkProxy();
      proxy.use(new NetworkProxy.Address("127.0.0.1", port()));
      return proxy;
    }

    int port() {
      return server.getLocalPort();
    }

    List<String> requests() {
      return requests;
    }

    private void serve() {
      while (!server.isClosed()) {
        try (Socket client = server.accept()) {
          BufferedReader in =
              new BufferedReader(
                  new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII));
          String requestLine = in.readLine();
          int length = 0;
          for (String header = in.readLine();
              header != null && !header.isEmpty();
              header = in.readLine()) {
            if (header.regionMatches(true, 0, "Content-Length:", 0, 15)) {
              length = Integer.parseInt(header.substring(15).strip());
            }
          }
          // Se lee el cuerpo entero: cerrar con datos sin leer corta la conexión antes de tiempo.
          char[] body = new char[length];
          for (int read = 0; read < length; ) {
            int count = in.read(body, read, length - read);
            if (count < 0) {
              break;
            }
            read += count;
          }
          requests.add(requestLine);
          OutputStream out = client.getOutputStream();
          out.write(
              ("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n"
                      + "Content-Length: 3\r\nConnection: close\r\n\r\nabc")
                  .getBytes(StandardCharsets.US_ASCII));
          out.flush();
        } catch (IOException e) {
          // El servidor se cerró al terminar la prueba, o el cliente cortó la conexión.
        }
      }
    }

    @Override
    public void close() throws IOException {
      server.close();
      try {
        thread.join();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
