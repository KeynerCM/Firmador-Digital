package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.europa.esig.dss.spi.client.http.DataLoader;
import eu.europa.esig.dss.spi.exception.DSSExternalResourceException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecentResponsesTest {

  private static final String CRL = "http://fdi.example/ca.crl";

  /** Cargador falso: responde lo que se le indique y anota cada descarga. */
  private static final class FakeLoader implements DataLoader {
    private static final long serialVersionUID = 1L;

    final HashMap<String, byte[]> responses = new HashMap<>();
    final ArrayList<String> downloads = new ArrayList<>();
    String contentType;
    int failuresLeft;

    @Override
    public byte[] get(String url) {
      downloads.add("GET " + url);
      if (failuresLeft > 0) {
        failuresLeft--;
        throw new DSSExternalResourceException("sin conexión");
      }
      return responses.get(url);
    }

    @Override
    public DataAndUrl get(List<String> urls) {
      throw new UnsupportedOperationException();
    }

    @Override
    public byte[] post(String url, byte[] content) {
      downloads.add("POST " + url + " " + new String(content, StandardCharsets.UTF_8));
      return ("respuesta a " + new String(content, StandardCharsets.UTF_8))
          .getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void setContentType(String contentType) {
      this.contentType = contentType;
    }
  }

  private final FakeLoader loader = new FakeLoader();
  private final AtomicLong now = new AtomicLong();
  private RecentResponses recent;

  @BeforeEach
  void create() {
    recent = new RecentResponses(loader, now::get);
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  @Test
  void theSameCrlIsDownloadedOnceWhileItIsRecent() {
    loader.responses.put(CRL, bytes("crl"));

    assertThat(recent.get(CRL)).isEqualTo(bytes("crl"));
    now.addAndGet(RecentResponses.LIFETIME.toNanos() - 1);
    assertThat(recent.get(CRL)).isEqualTo(bytes("crl"));

    assertThat(loader.downloads).containsExactly("GET " + CRL);
  }

  @Test
  void anOldAnswerIsDownloadedAgain() {
    loader.responses.put(CRL, bytes("crl"));
    recent.get(CRL);
    now.addAndGet(RecentResponses.LIFETIME.toNanos());
    loader.responses.put(CRL, bytes("crl nueva"));

    assertThat(recent.get(CRL)).isEqualTo(bytes("crl nueva"));
    assertThat(loader.downloads).hasSize(2);
  }

  @Test
  void callersGetCopiesThatCannotChangeTheMemory() {
    loader.responses.put(CRL, bytes("crl"));
    byte[] first = recent.get(CRL);
    first[0] = 'X';

    assertThat(recent.get(CRL)).isEqualTo(bytes("crl"));
  }

  @Test
  void failuresAndEmptyAnswersAreNotRemembered() {
    loader.failuresLeft = 1;
    loader.responses.put(CRL, bytes("crl"));
    assertThatThrownBy(() -> recent.get(CRL)).isInstanceOf(DSSExternalResourceException.class);
    assertThat(recent.get(CRL)).isEqualTo(bytes("crl"));

    loader.responses.put("http://fdi.example/vacia.crl", new byte[0]);
    recent.get("http://fdi.example/vacia.crl");
    recent.get("http://fdi.example/vacia.crl");

    assertThat(loader.downloads)
        .containsExactly(
            "GET " + CRL,
            "GET " + CRL,
            "GET http://fdi.example/vacia.crl",
            "GET http://fdi.example/vacia.crl");
  }

  @Test
  void ocspAnswersAreRememberedPerRequest() {
    String ocsp = "http://ocsp.example/ocsp";

    assertThat(recent.post(ocsp, bytes("certificado 1")))
        .isEqualTo(bytes("respuesta a certificado 1"));
    recent.post(ocsp, bytes("certificado 1"));
    recent.post(ocsp, bytes("certificado 2"));

    assertThat(loader.downloads)
        .containsExactly("POST " + ocsp + " certificado 1", "POST " + ocsp + " certificado 2");
  }

  @Test
  void aListOfAddressesUsesTheFirstThatAnswersAndRemembersIt() {
    String mirror = "http://espejo.example/ca.crl";
    loader.responses.put(mirror, bytes("crl"));
    loader.failuresLeft = 1;

    DataLoader.DataAndUrl first = recent.get(List.of(CRL, mirror));
    DataLoader.DataAndUrl again = recent.get(List.of(mirror));

    assertThat(first.getUrlString()).isEqualTo(mirror);
    assertThat(first.getData()).isEqualTo(bytes("crl"));
    assertThat(again.getData()).isEqualTo(bytes("crl"));
    assertThat(loader.downloads).containsExactly("GET " + CRL, "GET " + mirror);
  }

  @Test
  void aListWhereNothingAnswersFails() {
    loader.failuresLeft = 2;

    assertThatThrownBy(() -> recent.get(List.of(CRL, "http://espejo.example/ca.crl")))
        .isInstanceOf(DSSExternalResourceException.class);
    assertThatThrownBy(() -> recent.get(List.of("http://fdi.example/no-existe.crl")))
        .isInstanceOf(DSSExternalResourceException.class);
  }

  @Test
  void theMemoryKeepsOnlyTheMostRecentEntries() {
    for (int i = 0; i <= RecentResponses.MAX_ENTRIES; i++) {
      String url = "http://fdi.example/" + i + ".crl";
      loader.responses.put(url, bytes("crl " + i));
      recent.get(url);
    }

    assertThat(recent.size()).isEqualTo(RecentResponses.MAX_ENTRIES);
    recent.get("http://fdi.example/0.crl");
    assertThat(loader.downloads).hasSize(RecentResponses.MAX_ENTRIES + 2);
  }

  @Test
  void theContentTypeGoesToTheRealLoader() {
    recent.setContentType("application/ocsp-request");

    assertThat(loader.contentType).isEqualTo("application/ocsp-request");
  }
}
