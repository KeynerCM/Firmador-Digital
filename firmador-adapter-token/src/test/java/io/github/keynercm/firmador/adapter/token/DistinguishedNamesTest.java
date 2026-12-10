package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;

import javax.security.auth.x500.X500Principal;
import org.junit.jupiter.api.Test;

class DistinguishedNamesTest {

  @Test
  void readsTheCommonNameOfACostaRicanCertificate() {
    X500Principal principal =
        new X500Principal(
            "CN=KEYNER PRUEBA (FIRMA), OU=CIUDADANO, O=PERSONA FISICA, C=CR,"
                + " SERIALNUMBER=CPF-01-0000-0000");

    assertThat(DistinguishedNames.commonName(principal)).contains("KEYNER PRUEBA (FIRMA)");
  }

  @Test
  void unescapesSpecialCharacters() {
    X500Principal principal = new X500Principal("CN=\"Pérez, Ana + Co\", O=Ejemplo");

    assertThat(DistinguishedNames.commonName(principal)).contains("Pérez, Ana + Co");
  }

  @Test
  void readsTheSerialNumberWithTheHolderId() {
    X500Principal principal =
        new X500Principal(
            "CN=PRUEBA (FIRMA), O=PERSONA FISICA, C=CR, SERIALNUMBER=CPF-01-0234-0567");

    assertThat(DistinguishedNames.serialNumber(principal)).contains("CPF-01-0234-0567");
    assertThat(DistinguishedNames.serialNumber(new X500Principal("CN=Sin serie"))).isEmpty();
  }

  @Test
  void isEmptyWhenThereIsNoCommonName() {
    assertThat(DistinguishedNames.commonName(new X500Principal("O=Sin CN, C=CR"))).isEmpty();
  }
}
