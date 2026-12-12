package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Cambio de la autoridad de sellado de tiempo sin reiniciar el programa. */
class DssTrustServicesTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(5);

  @Test
  void productionStartsWithTheSinpeTimestampAuthority() {
    assertThat(DssTrustServices.costaRica(TIMEOUT).timestampAuthority())
        .contains(DssTrustServices.TSA_SINPE);
  }

  @Test
  void switchesTheTimestampAuthorityForTheNextSignature() {
    DssTrustServices services = DssTrustServices.costaRica(TIMEOUT);
    URI other = URI.create("https://tsa.example.org/tsr");

    services.useTimestampAuthority(other);

    assertThat(services.timestampAuthority()).contains(other);
    assertThat(services.timestampSource()).isPresent();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "ftp://tsa.example.org/",
        "file:///C:/tsa",
        "tsa.example.org",
        "https://usuario:clave@tsa.example.org/",
        "https://tsa.example.org/#fragmento",
        "https:///sin-servidor"
      })
  void rejectsAddressesThatAreNotAPlainHttpServer(String address) {
    DssTrustServices services = DssTrustServices.costaRica(TIMEOUT);

    assertThatThrownBy(() -> services.useTimestampAuthority(URI.create(address)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(services.timestampAuthority()).contains(DssTrustServices.TSA_SINPE);
  }

  @Test
  void servicesWithAnOfflineSourceCannotSwitch() {
    DssTrustServices services = TestPki.create().trustServices();

    assertThat(services.timestampAuthority()).isEmpty();
    assertThatThrownBy(() -> services.useTimestampAuthority(URI.create("https://tsa.example.org/")))
        .isInstanceOf(IllegalStateException.class);
  }
}
